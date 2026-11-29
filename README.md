# AutoTrader

A Fabric client mod that automates buying from one villager trade and
depositing the results into a chest. Built on the same step-queue/
pathfinder/camera/config/HUD skeleton as WhyEnchant, but the routine is
different: walk to villager -> open trade -> select offer -> buy
repeatedly until low on emeralds or out of stock -> walk to the deposit
chest -> drop off the haul -> (optionally) swing by an emerald chest ->
repeat.

## Before you build

This can't be compiled in the environment I wrote it in (no network
access at all — it can't reach Mojang's, Fabric's, or Gradle's
servers), so **I haven't compiled or run this**, and the `.class`
files don't exist yet anywhere. Treat the source as a solid first
draft, not a tested jar. The project already has a working Gradle
wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) and a
`settings.gradle` pointing at Fabric's plugin repo, so on a machine
with internet access all you need is:

1. In `gradle.properties`, fill in the exact `yarn_mappings`,
   `loader_version`, and `fabric_version` that match your Minecraft
   ~26.3 install (whatever versions WhyEnchant itself was built
   against — check its `build.gradle`/`gradle.properties` if you have
   the source, or look them up at https://fabricmc.net/develop).
2. `./gradlew build` (or `gradlew.bat build` on Windows) from inside
   this folder — the first run downloads Gradle itself plus Minecraft/
   Yarn/Fabric, so it needs internet and will take a few minutes.
3. The finished jar lands in `build/libs/autotrader-0.1.0.jar` — drop
   that into your `.minecraft/mods/` folder alongside Fabric API.

## Known gaps / things to check against your actual client

- **`PathWalk` teleports along the BFS path** instead of driving real
  per-tick movement input. That's fine for a short, obstacle-free room
  (villager pen to chest) but will look wrong and may desync on a
  server with anti-cheat movement checks. Replace it with incremental
  `player.setDeltaMovement(...)` steps toward each waypoint, one
  waypoint every few ticks, if you need it to look like normal walking.
- **Trade mechanics**: a villager's selected offer is executed by
  clicking slot `2` (the result slot) of the `MerchantMenu`; the game
  auto-fills the payment slots from your inventory when an offer is
  selected via `ServerboundSelectTradePacket`. `MerchantOffer.isOutOfStock()`
  tells you when that offer needs to restock (villagers restock
  periodically, roughly once per in-game day, or when their
  profession's job-site block is worked). The restock wait in
  `ModConfig.restockWaitSec` is a crude poll; you may want to just stop
  and resume later instead of idling in front of the villager for a
  long restock window.
- **Exact class/method names** (`MerchantMenu`, `ServerboundSelectTradePacket`,
  `MerchantOffer`, etc.) are vanilla Mojang-mapped names as of recent
  Minecraft versions. I don't have your exact "26.3" mappings to verify
  against, so double check these compile and rename anything that
  moved.
- No GUI screen — configure via chat commands (below). Add a `Screen`
  later if you want click-to-set like WhyEnchant has.

## Setup in-game

```
/autotrader setvillager        # stand where you'll trade, run this
/autotrader face north         # which way to look once there
/autotrader slot 0              # which of the villager's trades to buy
/autotrader setchest            # stand at the deposit chest, run this
/autotrader setemeraldchest     # optional: a chest to restock emeralds from
/autotrader start
/autotrader status
/autotrader stop
```

## Server-rules note

Most survival servers ban unattended trading/farming bots in their
rules even though it isn't illegal — if you get caught the usual
outcome is a ban and sometimes an economy rollback. That's on you to
weigh; nothing here tries to disguise the bot's input as a human's or
evade anti-cheat, so it won't hide what it's doing from server-side
detection either.
