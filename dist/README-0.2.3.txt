MTR Freight 0.2.3
=================

Minecraft 1.20.1 / Fabric
Requires:
- Fabric Loader >= 0.16.13
- Fabric API
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.0 (>=1.2.0) — required for wallet, bills and pricing

Put the jar in the instance's mods folder. Client and server need the mod.
The server also needs MTR and MTRFares.

Changes in 0.2.3:
- Fixed packages being returned to "pending" mid-transit. Trains waiting in a
  depot are no longer treated as lost; a vehicle is only considered missing
  when its snapshot never appeared or has not been refreshed for 45 seconds
  (and route/dimension mismatches are only checked while it is on a route).
- Fixed terminus delivery. When a train enters the depot at the end of its
  route, a terminal event is now emitted once using the route and departure
  index remembered from the last platform stop, so packages alighting at the
  terminus are unloaded immediately instead of waiting for the next departure.
  Terminal events are deduplicated separately from platform stop events.
- Loading now checks the planned boarding platform, so packages do not board
  the wrong visit when a route calls at the same station more than once.
- Terminal station resolution uses the last stop of the route (MTR route data
  repeats the first station at the end of the list).

0.2.2 changes are included:
- The /mtrcargo status panel is filtered by permission: operators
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

SHA256: B5C9162465522FC082D3F39EEAA1BE3E84319C04E941B109D7ED3B1430B6EA40
