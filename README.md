<h1 align="center">
  <b>Blackblock Topper</b>
</h1>
<div align="center">
  👷🏼 Stuff that goes <i>on top</i> of the other mods and doesn't add anything on its own
</div>

## Introduction

Screens about what the other modules of the [BlackBlock.rocks](https://blackblock.rocks) server bring.

This branch is the module for [Basalt](https://github.com/blackblock-rocks/blackblock-basalt), Minecraft 26.4. The Fabric mod is
on the `1.21.11` branch; what differs from it is listed below. Players need no mod.

## The creative screen

`/blackblock creative` shows the items of all modules, in seven sections or all together. Minecraft's own creative menu can never
have them, since each client fills that from the items it knows by itself.

| Click | With an empty hand | With something in the hand |
|---|---|---|
| left | takes one | throws it away |
| right | takes one | throws one of it away |
| middle, or with shift | takes a full stack | a middle click leaves it, one with shift does as one without |

- Who may: holders of `blackblock.command.creative`, or operators of level 2 while no permission source says otherwise, **and** only
  in creative mode. Both are asked at every click. In another mode the screen shows and gives nothing, and throws nothing away
  either; when the right ends, the next click on an item closes the screen.
- What it gives is always a new item, without an owner, contents or anything else that somebody's own has.
- The [stand-in](https://github.com/blackblock-rocks/blackblock-basalt/blob/main/docs/module-development.md#content-while-your-module-is-not-installed)
  of an item whose module is missing is never thrown away, nor is a bundle or box with one in it.
- The buttons below sort by number, by name, or by what the player did most with an item, and turn the order round.

## The statistics screen

`/bbstats`, or `/bbstats gui`, shows players what they did themselves with the things of the modules. Everybody may. Minecraft's own
statistics screen cannot show any of it, as clients do not know these statistics.

- One tab has the statistics the modules count, such as the chairs sat in, each with an icon. The other has the items of the
  creative screen with what Minecraft counts of each: mined, crafted, used, broken, picked up and dropped.
- A button hides what is still zero. Those beside it sort, items by each of the counts as well, and turn the order round.
- A click on something says it in chat, as it is at that moment. Nothing can be taken from the screen, in creative mode either.

## Catalogues

Which items there are to show, and where, each module says in a file of its own, `data/blackblock/catalogue/<module>.json`:

```json
{
  "sections": {"food": {"blackblock:lava_mug": 542025}},
  "statistics": {"blackblock:logs_stripped": "minecraft:oak_log"},
  "left_out": {"A die turns into it when it is thrown.": ["blackblock:dice_rolling"]}
}
```

- The sections are `building_blocks`, `functional_blocks`, `cosmetics`, `mob_heads`, `food`, `minigame_items` and `other_items`. An
  item may be in several. The number sorts it among those of all modules.
- `statistics` names the item that stands for each statistic of the module.
- `left_out` holds the items that are in no section on purpose, by the reason why. Topper itself does not read it: the world test
  `topper_every_item_is_in_one_catalogue` does, and fails for an item that is in no file, so that a new one is not forgotten.

Topper reads the files at the start and at `/reload`; the log names once what is in them and in no module. No module needs topper,
and without topper nobody reads the files.

`scripts/old_catalogue.py` made them from the calls of the Fabric mods, and compares them: `python3 scripts/old_catalogue.py
<directory of the Fabric mods> <directory of the modules>`. Its own test is `python3 scripts/test_old_catalogue.py`.

## Building

A prepared Basalt checkout is expected at `../../blackblock-basalt` and the eight modules beside this one, since the world tests run
with all of them. `-PbasaltDir`, `-PcoreDir`, `-PbelongingsDir`, `-PgreeneryDir`, `-PcosmeticsDir`, `-PextraDir`, `-PbrillianceDir`,
`-PtransportDir` and `-PstructureDir` name others by absolute path. The module itself compiles against the engine alone.

```sh
./gradlew jar        # build/libs/blackblock-topper-*.jar, installed in mods/ next to the others
./gradlew gameTest   # this module's world tests, all named topper_*
```

## Different from the Fabric mod

- The creative screen gives only in creative mode. The mod gave whoever could open it anything in survival too, and went on when the
  right to it had ended.
- A click of a player who may not take things does not empty the hand.
- Items the mod did not show are there: the flow chest, the shop chest, the marker, the player compass, the lava mug and the Amish
  beard. So are five statistics: the time spent AFK and asleep, and what was bought and earned in shop chests.
- Statistics that players make, with `/bbstats stats` and `/bbstats players`, are gone; a scoreboard does the same. What a world has
  stored of them (`blackblock_custom_stats`) is neither read nor touched.
- A click made on the list before, which arrives when the next one is there, is ignored.

## Authors
- **Jelle De Loecker** -  *Follow* me on *Github* ([:octocat:@skerit](https://github.com/skerit)) and on  *Mastodon* ([🐦@skerit@blackblock.rocks](https://mastodon.blackblock.rocks/@skerit))
- **Jade Godwin** -  *Follow* me on *Github* ([:v:@jadedbanana](https://github.com/jadedbanana))! I don't have a Twitter.

See also the list of [contributors](https://github.com/blackblock-rocks/blackblock-topper/contributors) who participated in this project.
