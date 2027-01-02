# Pairing control messages v1

[Schema](../schemas/pairing-v1.json) · [Synthetic examples](../test-fixtures/pairing-v1.json)

This draft defines the exchange after two devices connect locally. It does not implement discovery, QR encoding, TLS, code generation or trust storage.

## Wire format

Each frame contains one UTF-8 JSON object of at most 4096 bytes. Reject oversize frames before buffering, malformed UTF-8, duplicate keys, unpaired surrogates and trailing data before schema validation. Reject unknown fields and versions. Never log payloads.

The initiator A picks a fresh 128-bit random session identifier encoded as 32 lowercase hexadecimal characters. Both peers bind it to one connection and use it for every message. The session ID correlates messages and grants no authority. Derive sender roles from the connection. Display names are untrusted labels of 1–48 Unicode code points.

## Sequence

1. A sends request with its platform, name and entry method. A QR entry requires a valid, unused invitation before starting. An expired invitation cannot be reused.
2. B sends accept with its platform and name to start comparison. Acceptance alone grants no trust.
3. Both screens display a six-digit code bound to the authenticated exchange. The code stays off the wire. Each peer sends confirm once after explicit user approval. Either peer can confirm first.
4. Only two distinct confirmations on the same session reach confirmed. Persist trust only after the transport also verifies peer identity and exchange completion. A disconnect or mismatch during pairing discards pending approval.

Either side may cancel before completion. Reject duplicate votes, changed sessions, invalid order and messages after termination. Discard pending state on any error. Each peer starts a 60-second monotonic deadline when sending or receiving the request. At 60 seconds the attempt expires. No message extends it. Invitation lifetime is independent.

## Verification

With Node 24, run these commands from the repository root.

    npm ci --prefix shared/protocol --ignore-scripts
    npm test --prefix shared/protocol

The Node test model checks parsed messages and ordered traces. A and B are connection roles. Each trace step names a role and an example message. Frame decoding, invitation enforcement and real peer behavior still need native tests on Android and Windows.
