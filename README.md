# Lapisworks for NeoForge 26.3

**Unofficial port for Minecraft 26.3, NeoForge 26.3.0.98 through 26.3.0.102 and Java 25.** All credit for the original project goes to its original owners, authors and credited contributors. [Original project](https://github.com/Real-Luxof/Lapisworks) · [Pinned source and original notices](https://github.com/Real-Luxof/Lapisworks/tree/46d52aa7feba1559a61f779ee0ca0f7f5414f37b)

Please do not open pull requests on this fork. Send proposed changes for the original project to its maintainers under their contribution rules. Report problems specific to the NeoForge 26.3 port in this fork’s issue tracker when enabled. See the original material below for its authors, artist, translation, and contributor credits and relative asset links. Recorded attribution: Luxof (2025)

## Build the port

From the root of a local checkout of the `neoforge-26.3` branch, use JDK 25 and the Gradle wrapper in `port/`. Guide conversion also uses Python 3. The first build needs network access for the wrapper, plugins and ordinary Gradle dependencies.

Set `HEXPORT_MAVEN` to a Maven directory containing the exact paths and SHA-256 values in the [build-input lock](port/dependency-lock.json). Use the pinned Hex Casting JAR and POM and any additional files listed for this project. The historical HexPort-produced artifacts are currently available through the local build-input kit. A fresh checkout needs access to those exact files before it can build.

```sh
cd port
./gradlew "-PhexLocalMaven=${HEXPORT_MAVEN:?Set HEXPORT_MAVEN to the extracted maven directory}" :jar
```

In Windows PowerShell, run `cd port` followed by `.\gradlew.bat "-PhexLocalMaven=$env:HEXPORT_MAVEN" :jar`. The gameplay JAR appears in `port/build/libs/` relative to the repository root. Copy that JAR and its required mods into a fresh NeoForge 26.3.0.98 through 26.3.0.102 profile’s `mods/` directory.

### Required runtime dependencies

- Hex Casting `[1.0.0]`
- Kotlin for Forge `[6.4.0,)`

### Optional runtime integrations

Hexal `[0.3.1,)`, Hexical, Hierophantics, and EMI recipe display.

Curios `17.0.2+26.3` is available for a separately tested Minecraft 26.3 profile with NeoForge 26.3.0.98. [Curios 17.0.2](https://modrinth.com/mod/curios/version/bSnCUKKF)

### Pinned local build and verification inputs

- `at.petrak.hexcasting:hexcasting:1.0.0+26.3.r34.e4eb6b46ee9b` (pinned-base)
- `file:emi-port-forward-2.0.2+26.3+neoforge.jar` (compile-only-provider). [Exact publisher release](https://modrinth.com/mod/pf-emi/version/88eQm3EQ)
- `org.hexcasting.addons.fixture:hexal:0.3.1+26.3.1.r34.568681200796` (lapisworks-runtime)

## Notices

The upstream changelog credits Sheppo’s design suggestions. Original artwork and its retained credits are kept in source. Individual reused art remains subject to its applicable terms. The pinned upstream source remains at the repository root. The NeoForge 26.3 implementation, build, and guide inputs live in `port/`. [Port provenance](port/PORT-SOURCE.json)


## Original upstream documentation

# Lapisworks
[![powered by hexdoc](https://img.shields.io/endpoint?url=https://hexxy.media/api/v0/badge/hexdoc?label=1)](https://github.com/hexdoc-dev/hexdoc)

The cool idea for Hex Casting was fun to bring into reality.  

### FOR CODE READERS:  
- "What's the VAULT?"  
    I use it to fetch, drain and give items. You don't need to use it at all.  
    Prime example of usage in BeegInfusions.
- "What's `Flags.java`?"  
    Part of the VAULT. It's used to filter where to search for items. Just trust that the formulae'll work lmao.  
    Prime example of usage in BeegInfusions.
- "What's the `InventoryItem.java` interface?"  
    *Also* part of the VAULT. Implement it and the VAULT will be able to interact with items in your `InventoryItem`'s inventory.
- "What's a BeegInfusion"?  
    NBT-dependent or otherwise dynamic Amel imbuement of items.  
    Prime example in `EnhanceEnchantedBook.java`.
- "What's an SMindInfusion"?
    For now, any recipe that the pattern Imbue Mind uses or can use.  
    Prime examples in `MakeBuddingAmethyst.java` and `UnflayVillager.java`.

### LICENSE
This project is licensed under the [MIT License](LICENSE).

## Build inputs from public sources

To prepare the locked dependencies from public sources, use the [Hex Casting bootstrap](https://github.com/Dustin-Wleczyk/HexMod/blob/neoforge-26.3/port/README.md#build-from-source) with this port and its producer checkouts. Pass its Maven directory to the documented wrapper command.
