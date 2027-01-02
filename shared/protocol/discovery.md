# Local discovery v1

Open **Nearby devices** on both clients. Fling advertises an ephemeral service name with a platform label and random suffix, a UDP port and TXT entry `v=1` under `_fling._udp.local.`. Local peers can see this advertisement. The operating system may include its own hostname. Only use Nearby on networks where this is acceptable.

The current implementation lists untrusted endpoints, up to 32 services, on directly attached private IPv4 subnets. Virtual network interfaces may appear. IPv6, routed subnets and hostnames are unsupported. Enter the displayed IPv4 address and port together, separated by a colon. The port can change each time Nearby opens. Hosts on isolated Wi-Fi, networks blocking multicast or inbound UDP, or devices with local access restrictions may be unreachable.

## Reachability

Choosing Check sends one 24-byte UDP datagram to a single endpoint. It starts with the eight ASCII bytes `FLING?1:` and ends with a fresh 16-byte challenge. The reply substitutes `FLING!1:` and echoes the challenge. Require the same endpoint, matching challenge, exact length and a reply within 1800 ms. Ignore malformed requests. Reject self addresses, off-subnet peers, network and broadcast addresses, and ports below 1024.

Reachability is unauthenticated and temporary. Never use a reply as proof of identity or as permission to transfer. No pairing code, selection metadata or file contents are sent.

## Physical checks still required

1. Use two Android devices, then an Android device and a Windows PC. Try both ordinary Wi-Fi and a hotspot with client communication enabled.
2. Open Nearby on both. Compare the peer list against the other screen. Each client should omit itself.
3. Check in both directions. Repeat using the other device's displayed address and port. Confirm the result says reachable and unpaired.
4. Verify that an invalid address is rejected. Close Nearby on one side and check that a fresh manual check gets no response. Allow time for cached mDNS entries to expire.
5. Check cancellation, switching networks, Android backgrounding and closing Windows to the tray. Reopen Nearby to start a fresh session. Do not include addresses or other device data in public logs.
