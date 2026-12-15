MTR Freight 0.1.0 test build
============================

Minecraft 1.20.1 / Fabric
Requires:
- Fabric Loader >= 0.16.13
- Fabric API
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.0 (>=1.2.0) — required for wallet, bills and pricing

Put the jar in the instance's mods folder. Client and server need the mod.
The server also needs MTR and MTRFares.

Features in this build:
- Packing table + freight container + route freight checkbox
- Per-route "custom freight pricing" switch: mtr-freight formula or MTRFares route rules
- Fare multiplied by item count (ITEM mode) or occupied input slots (STACK mode)
- Packages placed in containers, loaded/unloaded in the background by trains
- Restart recovery, vehicle-loss recovery, transfer at intermediate stations
- Package item can be placed on the ground; empty-hand shift-right-click scatters contents
- Dedicated creative tab "MTR Freight"
- /mtrcargo status panel, Ctrl+F / C+F chord

SHA256: AD9212EA46E088FD5D98F8F885D2D7E27F60E604211EB0C0CF49AB74682A7965
