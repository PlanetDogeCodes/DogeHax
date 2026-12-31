# DogeHax

A Minecraft 1.12 utility client that runs in your browser, built on the WASM-GC build of Eaglercraft 1.12.

### What it is

DogeHax is a personal client with 133 modules — the usual combat, movement, player, render and misc stuff — all configurable from a ClickGUI. Settings, keybinds and your friends list save themselves in your browser, so nothing is lost between sessions.

Open the client's HTML file in a browser and it boots. That's the whole install. You need a browser with WebAssembly GC and JSPI — if JSPI is off, the page tells you how to switch it on.

### Using it

- **Right Shift** opens the ClickGUI. Every module lives in there, with its settings and bind.
- Chat commands start with `;` — `;friend add <player>`, `;friend remove <player>`, `;friend list`, `;gui`, `;credits`.
- **Config** keeps whole setups as `.dogex` files: save a few, swap between them, or hand one to a friend.

### The modules

- **Combat** — KillAura, CrystalAura, AnchorAura, BedAura, Surround, AutoCity, AutoTotem, AutoArmor, AutoWeapon, BowAimbot, BowSpam, ArrowDodge, Hitboxes, Reach, Velocity, Criticals, TriggerBot, AimAssist, AntiAnvil, AntiBot, MaceKill
- **Movement** — Flight, Speed, Step, Jesus, Scaffold, ElytraFly, ElytraBoost, SafeWalk, Blink, NoPush, NoPitchLimit, Sprint, AutoJump, NoJumpDelay, AutoWalk, AirJump, AntiVoid, ClickTP, FastFall, EntityControl, FastClimb, HighJump, LongJump, Parkour, ReverseStep, Slippy, Sneak, Spider
- **Player** — NoSlow, NoFall, AutoTool, AutoEat, AutoSoup, AutoPot, FastEat, NoEntityTrace, ChestStealer, MidClickPearl, HopperDupe, AutoDrop, AutoReplenish, AntiAFK, AntiHunger, AutoClicker, AutoFish, AutoGap, AutoLog, EXPThrower, InstantRebrek, NoRotate, InvMove, AutoRespawn, FastPlace, FastBreak
- **Render** — ESP, Tracers, Chams, Trajectories, Nametags, TargetHUD, BlockESP, HoleESP, StorageESP, TunnelESP, VoidESP, LightOverlay, Freecam, InvisSee, CameraNoClip, Zoom, FullBright, Keystrokes, ArmorHUD, PotionHUD, ModuleList, Watermark, InfoHUD, ComboCounter, Breadcrumbs, Trail, LogoutSpots, EntityOwner, NoRender, NoHurtCam, NoWeather, TimeChanger, WeatherChanger, NameProtect
- **Misc** — Timer, Spammer, Nuker, VeinMiner, Excavator, StashFinder, SpawnProofer, LiquidFiller, AutoSign, MiddleClickFriend, AutoAccept, AutoBreed, AutoMount, AutoNametag, AutoShearer, EndermanLook, Notifier, PacketCanceller, PacketLogger, ServerSpoof, AntiPacketKick, ClickGUI
- **Core** — ClickGui, Config

A few worth calling out:

- **MaceKill** — swing a mace while it's on and the hit lands with the damage of a fall you choose, up to 2,000 blocks.
- **HopperDupe** — open, deposit, close, reopen, cut. It waits for the server to confirm each step.
- **Chams** — players and mobs render through walls as full models, not boxes.
- **Config** — named `.dogex` setups you can save, load and share.

### Building it yourself

You need a JDK (17+) and Python 3. Everything else is already in the tree, including the TeaVM fork the client compiles with.

```
bash scripts/build_all.sh
```

That compiles the wasm, minifies the runtime JS with the bundled Closure Compiler, packs everything into one EPW and writes the finished client as a single HTML file in this folder.

### What's in here

- `src/game` — Minecraft 1.12 itself. Our patches are marked `DogeHax:` so they're easy to find.
- `src/main/java/dev/dogehax` — the client: modules, ClickGUI, settings, configs.
- `src/protocol-game` — the network protocol layer.
- `src/wasm-gc-teavm` — the browser platform layer.
- The rest of `src` is Eaglercraft's own loader and class-path sources. This build doesn't compile them.
- `wasm_gc_teavm` — the Gradle project that turns all of it into WebAssembly, plus the loader, asset packs and page template it needs.
- `scripts` — the build script and the EPW tools.

### Credits

- Eaglercraft — not created by me
- DogeHax — created and maintained by [PlanetDoge](https://github.com/PlanetDogeCodes)
- ClickGUI — 0129qw
- EaglercraftX 1.12 workspace — dhyeybg
- DogeHax client development — yhnhph

### Disclaimer

DogeHax is not affiliated with, endorsed by, or sponsored by Mojang Studios, Microsoft, or the creators of Eaglercraft. "Minecraft" is a trademark of Mojang Studios. All trademarks and registered trademarks are the property of their respective owners.

This software is provided "as is", without warranty of any kind. Most servers don't allow clients like this one — you're responsible for where you use it.

### Feedback

Bugs, ideas, or questions: [Discord](https://discord.gg/2Tz8wxv9yu)
