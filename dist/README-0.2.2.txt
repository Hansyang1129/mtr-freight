MTR Freight 0.2.2
=================

Minecraft 1.20.1 / Fabric
Requires:
- Fabric Loader >= 0.16.13
- Fabric API
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.0 (>=1.2.0) — required for wallet, bills and pricing

Put the jar in the instance's mods folder. Client and server need the mod.
The server also needs MTR and MTRFares.

Changes in 0.2.2:
- The /mtrcargo status panel is now filtered by permission: operators
  (permission level 2) see every package on the server, regular players only
  see the packages they sent themselves.

0.2.1 fixes are included:
- Interchange detection between platforms inside one station and between
  intersecting MTR station areas, using Station.connectedStations.
- Freight planning, transfers, containers, buffers and load/unload scans all use
  the connected-station group.
- A DELIVERED package on another platform of the destination group stays
  DELIVERED after a restart, even before MTR's station data is loaded.

0.2.0 features are included:
- Per-route custom freight pricing (base, per-km, min, max)
- "Pricing..." screen with Copy / Paste fare buttons
  Clipboard format: base,perkm,min,max (cents)
- Route "Carries freight" / "Custom freight pricing" checkbox labels
- Loop-route transfer and terminal/platform event dedupe fixes

SHA256: B7BBBB74AE4E5D577AF5B587EEBEE9729FD75BA7B186E64D7CE0450D8169816A
