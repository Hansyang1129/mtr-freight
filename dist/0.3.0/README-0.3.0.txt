MTR Freight 0.3.0
=================

Multi-version Fabric release for Minecraft 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4.

Requirements (use the matching jar and matching MTRFares build):
- Fabric Loader >= 0.16.13
- Fabric API for your Minecraft version
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.2 (>=1.2.2)
- Java 17

Put the matching mtr-freight-0.3.0-<mc>-fabric.jar in the instance's mods folder.
Client and server both need MTR Freight, MTR and MTRFares.

Changes in 0.3.0:
- Added Fabric targets for Minecraft 1.18.2, 1.19.2, 1.19.4, 1.20.1 and 1.20.4.
- One shared source tree with conditional compilation for version-specific APIs
  (rendering, registries, creative tabs, commands, menus, saved data, block codecs).
- Build system is parameterized with -Pmc_version and build_release.py builds,
  verifies and collects all five jars plus SHA256SUMS.txt in one command.
- Upgraded to MTRFares 1.2.2 on all five targets (wallet, bills and pricing).
- Preserved the 0.2.3 gameplay and network protocol; 1.20.1 keeps the same
  packet IDs and flow.

Note: MTRFares 1.2.2 is required on every target; use the MTRFares jar that
matches both your Minecraft version and loader.

SHA256:
de5099dc26b0444748513b12fd24406aa4baa6e3562a51d374d63df346a2badd  mtr-freight-0.3.0-1.18.2-fabric.jar
052ad8b91fa48c8c4247d89c1bdb9959c0742ade9457e8422cd552c7c28772c1  mtr-freight-0.3.0-1.19.2-fabric.jar
7b86742bfa615bd235d33d59a36e73664636348d10b946e9e8773a8a5e50af93  mtr-freight-0.3.0-1.19.4-fabric.jar
53ecaca270d0fc48fe8a7c7b4d0dc94627d26cff216f6ff27097579cfb4c3f9c  mtr-freight-0.3.0-1.20.1-fabric.jar
11ff4abd45b90d6cc5adf5cb324a9a833eccdf2616729e71acf84f48e4a623ca  mtr-freight-0.3.0-1.20.4-fabric.jar
