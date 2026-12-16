MTR Freight 0.3.1
=================

Multi-loader release for Minecraft 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 / 1.20.4.
Each Minecraft version has a Fabric jar and a Forge jar (10 jars total).

Requirements:
- Java 17
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.2 (>=1.2.2)
- Fabric: Fabric Loader >= 0.16.13 + Fabric API for your Minecraft version
- Forge: 1.18.2 40.x / 1.19.2 43.x / 1.19.4 45.x / 1.20.1 47.x / 1.20.4 49.x

Put the matching jar in the instance's mods folder:
  mtr-freight-0.3.1-<mc>-fabric.jar
  mtr-freight-0.3.1-<mc>-forge.jar

Client and server both need MTR Freight, MTR and MTRFares.

IMPORTANT for Forge: use an MTRFares 1.2.2 Forge jar rebuilt on or after
2026-12-16. Those builds contain the com.mtrfares.forge.MtrFaresForgeMod
@Mod("mtrfares") entry point. Earlier 1.2.2 Forge jars fail to load with:
  constructed 0 mods: [], but had 1 mods specified: [mtrfares]

Changes in 0.3.1:
- Added Forge targets for all five Minecraft versions.
- Shared common code now lives in src/main/java; Fabric and Forge platform
  implementations live in src/platform/fabric/java and src/platform/forge/java.
- Forge support covers registry lifecycle, networking, menus, creative tabs,
  event listeners and mod metadata across 1.18.2-1.20.4.
- Forge mod id is "mtrfreight"; registry namespace and resource paths remain
  "mtr-freight".
- Fixed the 0.3.0 Fabric 1.18.2 production bug where the BlockEntityType
  supplier was reached through remapped reflection. 1.18.2 now uses an access
  widener (Fabric) / access transformer (Forge) and calls
  BlockEntityType.Builder.of directly.
- 1.20.1 keeps the 0.2.3 gameplay, network protocol and packet IDs; 0.2.2
  Fabric clients can still join a 0.3.x 1.20.1 server.
- Builds are produced by one command: python build_release.py (10 targets).

Known limitation: client GUI flows (customPricing=false and allowNegative=false)
still need manual in-game verification; dedicated-server smoke tests cover
registration, mixins, MTRFares loading and startup for all 10 targets.

SHA256:
bed506ab8b4a9188a45a08acd55914f07d1ad69337960e863730df8972cee001  mtr-freight-0.3.1-1.18.2-fabric.jar
0d9b00124ecc6a6c6510f6a103017224f3649b9784b70eaab3be16ccb65d964e  mtr-freight-0.3.1-1.18.2-forge.jar
d251dfcc6804e75a6d3a70c770108b0052c25a5d9d71359adbc046b434767b27  mtr-freight-0.3.1-1.19.2-fabric.jar
9521af0421afd4538b6798c82bf842eb1c608e4a8b40a10d30baf2fd576edec4  mtr-freight-0.3.1-1.19.2-forge.jar
d72cfb7891eb400a1978565213132b48d3fdc1e9b092802241e003811b45cd16  mtr-freight-0.3.1-1.19.4-fabric.jar
9596e95b9faa5e0003d96c6f36a42928ed6c9fbc863e8945d2722cf75eb26a50  mtr-freight-0.3.1-1.19.4-forge.jar
3d103a1272f5db252e55fb8326f30b113a8c0c56e52d0eb40b8042f3bbd29e24  mtr-freight-0.3.1-1.20.1-fabric.jar
c11b9179cfdef5ed9b8e789ee47ee562f803d6bc8838a19966df8500fb45b74b  mtr-freight-0.3.1-1.20.1-forge.jar
fdc911a51bf7fe6faf5e11e6ee00d4b936e13e99824c8bd3e2c69aaa681b72d7  mtr-freight-0.3.1-1.20.4-fabric.jar
4b5a5f87877a7491b2362736f6c63c9774d14685fba02b78d429c52482a47830  mtr-freight-0.3.1-1.20.4-forge.jar
