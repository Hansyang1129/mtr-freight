MTR Freight 0.2.1
=================

Minecraft 1.20.1 / Fabric
Requires:
- Fabric Loader >= 0.16.13
- Fabric API
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.0 (>=1.2.0) — required for wallet, bills and pricing

Put the jar in the instance's mods folder. Client and server need the mod.
The server also needs MTR and MTRFares.

Changes in 0.2.1:
- Fixed interchange detection between platforms inside one station and between
  intersecting MTR station areas. Stations connected by MTR's
  Station.connectedStations are now treated as one freight interchange group.
- Freight planning, transfer search, containers, buffers and load/unload scans
  all use the connected-station group, so a package unloaded at one platform can
  be stored in a container on another platform of the same interchange and board
  the next train there.
- Plan segments still keep the actual board/alight station IDs; runtime matching
  uses the group.
- Verified with a two-leg transfer: Y 1 -> 3, transfer inside the 3/4 group,
  then X 4 -> 2, ending DELIVERED in the station 2 container.
- A DELIVERED package in another platform of the destination group stays
  DELIVERED after a restart, even before MTR's station data is loaded.

0.2.0 features are included:
- Per-route custom freight pricing (base, per-km, min, max)
- "Pricing..." screen with Copy / Paste fare buttons
  Clipboard format: base,perkm,min,max (cents)
- Route "Carries freight" / "Custom freight pricing" checkbox labels
- Loop-route transfer and terminal/platform event dedupe fixes

SHA256: 0FC9131F729A39329E5C1F1687C641352487B756AAE3C962F2BF10096DEE9A11
