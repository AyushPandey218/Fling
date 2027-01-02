use mdns_sd::{IfKind, Receiver, ServiceDaemon, ServiceEvent, ServiceInfo};
use std::{
    collections::BTreeMap,
    net::{Ipv4Addr, SocketAddr, SocketAddrV4, UdpSocket},
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex,
    },
    time::Duration,
};
use uuid::Uuid;

const SERVICE: &str = "_fling._udp.local.";
const QUESTION: &[u8; 8] = b"FLING?1:";
const ANSWER: &[u8; 8] = b"FLING!1:";
const UNAVAILABLE: &str = "No local network available. Check Wi-Fi or hotspot and reopen Nearby.";
type Networks = Vec<(Ipv4Addr, Ipv4Addr)>;

fn networks() -> Networks {
    let mut all: Networks = if_addrs::get_if_addrs()
        .unwrap_or_default()
        .into_iter()
        .filter_map(|item| match item.addr {
            if_addrs::IfAddr::V4(v) if v.ip.is_private() && !v.netmask.is_unspecified() => {
                Some((v.ip, v.netmask))
            }
            _ => None,
        })
        .collect();
    all.sort();
    all.dedup();
    all
}

fn route(peer: SocketAddrV4, nets: &Networks) -> Option<Ipv4Addr> {
    let ip = *peer.ip();
    if peer.port() < 1024 || !ip.is_private() || nets.iter().any(|(own, _)| *own == ip) {
        return None;
    }
    for &(own, mask) in nets {
        let m = u32::from(mask);
        let p = u32::from(ip);
        if p & m == u32::from(own) & m && p & !m != 0 && p & !m != !m {
            return Some(own);
        }
    }
    None
}

fn response(bytes: &mut [u8]) -> bool {
    if bytes.len() != 24 || !bytes.starts_with(QUESTION) {
        return false;
    }
    bytes[..8].copy_from_slice(ANSWER);
    true
}

fn probe(socket: UdpSocket, peer: SocketAddrV4) -> Result<(), ()> {
    socket
        .set_read_timeout(Some(Duration::from_millis(1800)))
        .map_err(|_| ())?;
    socket.connect(peer).map_err(|_| ())?;
    let mut request = [0; 24];
    request[..8].copy_from_slice(QUESTION);
    request[8..].copy_from_slice(Uuid::new_v4().as_bytes());
    socket.send(&request).map_err(|_| ())?;
    let mut reply = [0; 25];
    let count = socket.recv(&mut reply).map_err(|_| ())?;
    response(&mut request);
    if reply[..count] == request {
        Ok(())
    } else {
        Err(())
    }
}

struct Browse {
    daemon: ServiceDaemon,
    events: Receiver<ServiceEvent>,
    name: String,
}

impl Drop for Browse {
    fn drop(&mut self) {
        let _ = self.daemon.stop_browse(SERVICE);
        let _ = self.daemon.unregister(&self.name);
        let _ = self.daemon.shutdown();
    }
}

fn browse(nets: &Networks, port: u16) -> Option<Browse> {
    let id = Uuid::new_v4().simple().to_string();
    let instance = format!("Fling-Windows-{}", &id[..8]);
    let ips: Vec<_> = nets.iter().map(|(ip, _)| ip.to_string()).collect();
    let info = ServiceInfo::new(
        SERVICE,
        &instance,
        &format!("fling-{id}.local."),
        ips.join(",").as_str(),
        port,
        &[("v", "1")][..],
    )
    .ok()?;
    let name = info.get_fullname().to_owned();
    let daemon = ServiceDaemon::new().ok()?;
    let start = || {
        daemon.disable_interface(IfKind::All)?;
        for &(ip, _) in nets {
            daemon.enable_interface(IfKind::Addr(ip.into()))?;
        }
        daemon.register(info)?;
        daemon.browse(SERVICE)
    };
    match start() {
        Ok(events) => Some(Browse {
            daemon,
            events,
            name,
        }),
        Err(_) => {
            let _ = daemon.shutdown();
            None
        }
    }
}

pub struct Nearby {
    active: Arc<AtomicBool>,
    nets: Networks,
    port: u16,
    browse: Option<Browse>,
    peers: BTreeMap<String, SocketAddrV4>,
}

impl Drop for Nearby {
    fn drop(&mut self) {
        self.active.store(false, Ordering::Release)
    }
}

impl Nearby {
    fn start(nets: Networks) -> Result<Self, &'static str> {
        let socket = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0)).map_err(|_| UNAVAILABLE)?;
        socket
            .set_read_timeout(Some(Duration::from_millis(400)))
            .map_err(|_| UNAVAILABLE)?;
        let port = socket.local_addr().map_err(|_| UNAVAILABLE)?.port();
        let active = Arc::new(AtomicBool::new(true));
        let running = active.clone();
        let allowed = nets.clone();
        std::thread::Builder::new()
            .spawn(move || {
                let mut buf = [0; 25];
                while running.load(Ordering::Acquire) {
                    let packet = socket.recv_from(&mut buf);
                    if packet.is_err() {
                        std::thread::sleep(Duration::from_millis(20));
                        continue;
                    }
                    if let Ok((n, SocketAddr::V4(from))) = packet {
                        if response(&mut buf[..n])
                            && route(from, &allowed).is_some()
                            && running.load(Ordering::Acquire)
                        {
                            let _ = socket.send_to(&buf[..n], from);
                            std::thread::sleep(Duration::from_millis(30));
                        }
                    }
                }
            })
            .map_err(|_| UNAVAILABLE)?;
        Ok(Self {
            active,
            port,
            browse: browse(&nets, port),
            nets,
            peers: BTreeMap::new(),
        })
    }

    fn snapshot(&mut self) -> Snapshot {
        if let Some(b) = &self.browse {
            for evt in b.events.try_iter().take(128) {
                match evt {
                    ServiceEvent::ServiceResolved(info) => {
                        let key = info.get_fullname().to_owned();
                        self.peers.remove(&key);
                        if key == b.name
                            || info.get_property_val_str("v") != Some("1")
                            || self.peers.len() >= 32
                        {
                            continue;
                        }
                        if let Some(addr) = info
                            .get_addresses_v4()
                            .into_iter()
                            .map(|ip| SocketAddrV4::new(ip, info.get_port()))
                            .find(|a| route(*a, &self.nets).is_some())
                        {
                            self.peers.insert(key, addr);
                        }
                    }
                    ServiceEvent::ServiceRemoved(_, name) => {
                        self.peers.remove(&name);
                    }
                    _ => {}
                }
            }
        }
        let mut peers: Vec<_> = self.peers.values().map(ToString::to_string).collect();
        peers.sort();
        peers.dedup();
        Snapshot {
            addresses: self
                .nets
                .iter()
                .map(|(ip, _)| format!("{}:{}", ip, self.port))
                .collect(),
            peers,
            automatic: self.browse.is_some(),
        }
    }
}

#[derive(serde::Serialize)]
pub struct Snapshot {
    addresses: Vec<String>,
    peers: Vec<String>,
    automatic: bool,
}

pub type State = Mutex<Option<Nearby>>;

#[tauri::command]
pub fn nearby_list(
    window: tauri::WebviewWindow,
    state: tauri::State<'_, State>,
) -> Result<Snapshot, &'static str> {
    if !window.is_visible().unwrap_or(false) {
        return Err("hidden");
    }
    let nets = networks();
    let mut guard = state.lock().map_err(|_| UNAVAILABLE)?;
    if nets.is_empty() {
        *guard = None;
        return Err(UNAVAILABLE);
    }
    if guard.as_ref().is_none_or(|s| s.nets != nets) {
        *guard = None;
        *guard = Some(Nearby::start(nets)?);
    }
    guard.as_mut().map(Nearby::snapshot).ok_or(UNAVAILABLE)
}

#[tauri::command]
pub fn nearby_stop(state: tauri::State<'_, State>) {
    if let Ok(mut guard) = state.lock() {
        *guard = None
    }
}

#[tauri::command]
pub async fn nearby_check(
    address: String,
    state: tauri::State<'_, State>,
) -> Result<(), &'static str> {
    let invalid = "Enter another device's private IPv4 address and port on this subnet.";
    let peer = address
        .trim()
        .parse::<SocketAddrV4>()
        .map_err(|_| invalid)?;
    if peer.to_string() != address.trim() {
        return Err(invalid);
    }
    if state.lock().map_err(|_| UNAVAILABLE)?.is_none() {
        return Err(UNAVAILABLE);
    }
    let local = route(peer, &networks()).ok_or(invalid)?;
    tauri::async_runtime::spawn_blocking(move || {
        let socket = UdpSocket::bind((local, 0)).map_err(|_| UNAVAILABLE)?;
        probe(socket, peer).map_err(|_| "No reply. Keep Nearby open on both devices and retry.")
    })
    .await
    .map_err(|_| UNAVAILABLE)?
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn restrict_to_local_unicast() {
        let nets = vec![(
            "192.168.5.3".parse().unwrap(),
            "255.255.255.0".parse().unwrap(),
        )];
        for addr in [
            "192.168.5.3:5000",
            "192.168.5.0:5000",
            "192.168.5.255:5000",
            "192.168.6.4:5000",
            "192.168.5.4:22",
            "127.0.0.1:8080",
            "203.0.113.5:8080",
        ] {
            assert_eq!(route(addr.parse().unwrap(), &nets), None);
        }
        assert_eq!(
            route("192.168.5.4:5000".parse().unwrap(), &nets),
            Some(nets[0].0)
        );
    }
    #[test]
    fn fixed_packet_matches_android() {
        let mut bytes = *b"FLING?1:0123456789abcdef";
        assert!(response(&mut bytes));
        assert_eq!(&bytes, b"FLING!1:0123456789abcdef");
        assert!(!response(&mut bytes));
    }

    #[test]
    fn rejects_invalid_packets() {
        assert!(!response(&mut [0; 24]));
        assert!(!response(&mut QUESTION.to_vec()));
        assert!(!response(&mut [0; 25]));
    }
    #[test]
    fn local_exchange() {
        let socket = UdpSocket::bind("127.0.0.1:0").unwrap();
        socket
            .set_read_timeout(Some(Duration::from_secs(3)))
            .unwrap();
        let SocketAddr::V4(addr) = socket.local_addr().unwrap() else {
            unreachable!()
        };
        let worker = std::thread::spawn(move || {
            let mut bytes = [0; 25];
            let (n, from) = socket.recv_from(&mut bytes).unwrap();
            assert!(response(&mut bytes[..n]));
            socket.send_to(&bytes[..n], from).unwrap();
        });
        probe(UdpSocket::bind("127.0.0.1:0").unwrap(), addr).unwrap();
        worker.join().unwrap();
    }
}
