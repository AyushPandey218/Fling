import { useEffect, useRef, useState } from "react";
import { invoke } from "@tauri-apps/api/core";

type Snapshot = { addresses: string[]; peers: string[]; automatic: boolean };

export function Nearby({ close }: { close: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [list, setList] = useState<Snapshot>();
  const [error, setError] = useState("");
  const [address, setAddress] = useState("");
  const [result, setResult] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const panel = dialog.current!;
    panel.showModal();
    let active = true;
    let timer = 0;
    async function poll() {
      try {
        const next = await invoke<Snapshot>("nearby_list");
        if (!active) return;
        setList(next);
        setError("");
      } catch (e) {
        if (!active) return;
        if (e === "hidden") return close();
        setList(undefined);
        setError("No network available. Check Wi-Fi or hotspot access.");
      }
      timer = window.setTimeout(poll, 1500);
    }
    void poll();
    return () => {
      active = false;
      window.clearTimeout(timer);
      panel.close();
      void invoke("nearby_stop").catch(() => {});
    };
  }, [close]);

  async function check(value: string) {
    if (busy) return;
    setBusy(true);
    setAddress(value);
    setResult("Checking…");
    try {
      await invoke("nearby_check", { address: value });
      setResult("Reachable at " + value + ". Not paired.");
    } catch (e) {
      setResult(typeof e === "string" ? e : "No reply. Try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby="nearby-title" onCancel={close}>
      <header><h2 id="nearby-title">Nearby devices</h2><button onClick={close}>Done</button></header>
      <p>Keep Nearby open on both devices on the same Wi-Fi or hotspot.</p>
      {error && <p role="alert">{error}</p>}
      {list && <>
        <small>My address</small>
        {list.addresses.map(ip => <div key={ip}>{ip}</div>)}
        {!list.automatic && <p>Discovery unavailable. Enter an address below.</p>}
        {list.automatic && !list.peers.length && <p>Searching for devices…</p>}
        {list.peers.map(ip => (
          <button className="peer" key={ip} disabled={busy} onClick={() => check(ip)}>
            {ip} · Check
          </button>
        ))}
      </>}
      <form onSubmit={event => { event.preventDefault(); void check(address.trim()); }}>
        <label htmlFor="destination">Enter address</label>
        <input id="destination" autoComplete="off" maxLength={21} placeholder="IPv4:port"
          value={address} disabled={busy} onChange={e => { setAddress(e.target.value); setResult(""); }} />
        <button disabled={busy || !address.trim() || !list}>Check</button>
      </form>
      <p role="status">{result}</p>
    </dialog>
  );
}
