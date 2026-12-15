MTR Freight 0.2.0
=================

Minecraft 1.20.1 / Fabric
Requires:
- Fabric Loader >= 0.16.13
- Fabric API
- Minecraft Transit Railway 4.0.4 (>=4.0.4 <4.1)
- MTRFares 1.2.0 (>=1.2.0) — required for wallet, bills and pricing

Put the jar in the instance's mods folder. Client and server need the mod.
The server also needs MTR and MTRFares.

Highlights in 0.2.0:
- Per-route custom freight pricing: base fare, per-km fare, min fare and max fare
- "Pricing..." screen in the MTR route editor, with Copy / Paste fare buttons
  Clipboard format: base,perkm,min,max (cents)
- Route "Carries freight" and "Custom freight pricing" checkboxes now show labels
- Freight transfer on loop routes fixed: the second visit to the same station is no
  longer dropped by the stop-deduplication window
- Terminal/platform event dedupe is grouped by departure, preventing event storms
  during MTR simulation catch-up
- Locked MTRFares pricing mode still uses the MTRFares route rule/group

SHA256: F3A6A4D5F97CC5E7F0F490CD9501EA25A21009E727DE7BA261F0B3470A14122D
