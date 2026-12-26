#!/usr/bin/env python3
"""Makes the catalogue files of the modules from the calls the Fabric mods placed their items with, and holds the files to them.

    old_catalogue.py OLD_MODS MODULES            compares the files with the calls and counts them per mod and section
    old_catalogue.py OLD_MODS MODULES --write    writes the files first, keeping what they hold besides the calls

OLD_MODS is the directory the Fabric mods lie in (blackblock-belongings and so on), MODULES the one of the modules for Basalt,
a module's own directory being MODULES/PREFIX<name> with --prefix (blackblock- by default).
"""
import argparse
import json
import re
import sys
from collections import Counter
from pathlib import Path

SECTIONS = {
    'BUILDING_BLOCKS': 'building_blocks', 'FUNCTIONAL_BLOCKS': 'functional_blocks', 'COSMETICS': 'cosmetics', 'MOBHEADS': 'mob_heads',
    'FOOD': 'food', 'MINIGAME_ITEMS': 'minigame_items', 'OTHER_ITEMS': 'other_items',
}
MODULES = ('core', 'belongings', 'greenery', 'cosmetics', 'extra', 'brilliance', 'transport', 'structure')
COLOURS = ('white', 'light_gray', 'gray', 'black', 'brown', 'red', 'orange', 'yellow', 'lime', 'green', 'cyan', 'light_blue', 'blue',
           'purple', 'magenta', 'pink')

CALL = re.compile(r'set(CreativeScreen|StatisticsScreen)Placement\(\s*(.+?)\s*\)\s*;', re.S)
CONSTANT = re.compile(r'(?<=\s)([A-Z][A-Z0-9_]*)\s*=(?!=)\s*([^;]*);')
# Helpers of the old mods that make an id of a colour: the call, and what follows the colour in the id.
OF_COLOUR = {'createStool': '_stool', 'createGloncrete': '_gloncrete'}


def loops(source):
    """The five loops of the old calls by hand: the item expression, the number expression, and the ids in the order they were in."""
    return {
        # Sorted by translation key, which is the id after the same words for all of them.
        ('mobheads.get(i).asItem()', '300000 + i'): lambda: sorted(heads(source)),
        ('BlackblockCosmetics.COLORED_SHULKER_HATS[i]', '430101 + i'): lambda: [f'{colour}_shulker_hat' for colour in COLOURS],
        ('BlackblockCosmetics.COWBOY_HATS[i]', '430201 + i'): lambda: [f'{colour}_cowboy_hat' for colour in COLOURS],
        ('Flags.WOODEN_FLAG_ITEMS.get(i)', '679600 + i'): lambda: [f'{colour}_wooden_flag' for colour in COLOURS],
        ('Flags.IRON_FLAG_ITEMS.get(i)', '679700 + i'): lambda: [f'{colour}_iron_flag' for colour in COLOURS],
        ('Flags.SPECTRAL_FLAG_ITEMS.get(i)', '679800 + i'): lambda: [f'{colour}_spectral_flag' for colour in COLOURS],
    }


# Heads the old mod made through a helper of its own for each look, by hand: the kind of mob and what its looks are called.
HEADS_BY_HELPER = {
    'cat': 'all_black black british_shorthair calico jellie persian ragdoll red siamese tabby white'.split(),
    'frog': 'cold temperate warm'.split(),
    'panda': 'aggressive brown lazy normal playful weak worried'.split(),
    'sheep': COLOURS,
    'wolf': [look + mood for look in 'ashen black chestnut rusty snowy spotted striped woods'.split() for mood in ('', '_angry', '_tame')],
}


def heads(source):
    """Every head the old mod made: of a kind of mob, of one of its variants, of those a predicate picks, or through a helper."""
    text = re.sub(r'//[^\n]*', '', source)
    names = {f'{kind}_{look}' for kind, looks in HEADS_BY_HELPER.items() for look in looks}
    for call in re.finditer(r'=\s*create(?:WithPredicate)?\(\s*EntityType\.(\w+)\s*([^;]*)', text):
        look = re.search(r'"(\w+)"', call[2])
        names.add(call[1].lower() + (f'_{look[1]}' if look else ''))
    return {f'head_of_{name}' for name in names}


def constants(sources):
    """The id each constant of the mod's classes was registered with."""
    found = {}
    for text in sources:
        for name, value in CONSTANT.findall(text):
            coloured = re.match(r'(\w+)\(\s*DyeColor\.(\w+)', value)
            quoted = re.search(r'"([a-z0-9_:/]+)"', value)
            if coloured and coloured[1] in OF_COLOUR:
                found.setdefault(name, coloured[2].lower() + OF_COLOUR[coloured[1]])
            elif quoted:
                found.setdefault(name, quoted[1].removeprefix('blackblock:'))
    return found


def item_of(expression, known):
    """The id an expression such as BlackBlockBelongings.RUBY_BLOCK.asItem() or Items.DIAMOND names."""
    name = re.fullmatch(r'(\w+)\.([A-Z][A-Z0-9_]*)(?:\.asItem\(\))?', expression)
    if not name:
        raise ValueError(f'cannot read the item of {expression}')
    if name[1] == 'Items':
        return f'minecraft:{name[2].lower()}'
    if name[2] not in known:
        raise ValueError(f'nobody registers {expression}')
    return f'blackblock:{known[name[2]]}'


def read_calls(registry, known, by_hand):
    """The placements as (item, number, sections) and the icons as (statistic, item), in the order of the calls, and how many calls."""
    placed, icons, calls = [], [], 0
    text = re.sub(r'//[^\n]*', '', registry)
    for kind, inside in CALL.findall(text):
        parts = [part.strip() for part in inside.split(',')]
        if kind == 'StatisticsScreen':
            icons.append((item_of(parts[0], known), item_of(parts[1], known)))
            continue
        calls += 1
        sections = [SECTIONS[part.removeprefix('CreativeTab.')] for part in parts[2:]]
        if re.fullmatch(r'\d+', parts[1]):
            placed.append((item_of(parts[0], known), int(parts[1]), sections))
            continue
        ids = by_hand.get((parts[0], parts[1]))
        if ids is None:
            raise ValueError(f'no ids by hand for the loop over {parts[0]}')
        first = int(parts[1].split('+')[0])
        placed.extend((f'blackblock:{name}', first + place, sections) for place, name in enumerate(ids()))
    return placed, icons, calls


def read_old(directory):
    """What each Fabric mod placed, by the name of the mod."""
    old = {}
    for registry in sorted(Path(directory).glob('blackblock-*/src/main/java/rocks/blackblock/*/compat/TopperInfoRegistry.java')):
        mod = registry.parent.parent
        # What was left of blackblock-tools had moved to the others before the last version of topper.
        if mod.name == 'tools':
            continue
        sources = {path.name: path.read_text(encoding='utf-8') for path in sorted(mod.rglob('*.java'))}
        by_hand = loops(sources.get('Mobheads.java', ''))
        old[mod.name] = read_calls(registry.read_text(encoding='utf-8'), constants(sources.values()), by_hand)
    return old


def items_of(module):
    """The items a module has: those with a name in its language file and those with a model."""
    assets = module / 'src/main/resources/assets'
    named = [key for path in assets.glob('*/lang/en_us.json') for key in json.loads(path.read_text(encoding='utf-8'))]
    found = {match[1] for match in (re.fullmatch(r'(?:item|block)\.blackblock\.([a-z0-9_]+)', key) for key in named) if match}
    found |= {path.stem for path in (assets / 'blackblock/items').glob('*.json')}
    return {f'blackblock:{name}' for name in found}


def catalogue_path(module, name):
    return module / f'src/main/resources/data/blackblock/catalogue/{name}.json'


def read_catalogue(path):
    return json.loads(path.read_text(encoding='utf-8')) if path.is_file() else {}


def merge(catalogue, placed, icons):
    """Puts the old placements into a catalogue and sorts each section by number; whatever else it holds stays."""
    sections = {name: dict(catalogue.get('sections', {}).get(name, {})) for name in SECTIONS.values()}
    for item, number, places in placed:
        for place in places:
            sections[place][item] = number
    merged = {'sections': {name: dict(sorted(items.items(), key=lambda entry: entry[1])) for name, items in sections.items() if items}}
    statistics = dict(catalogue.get('statistics', {})) | dict(icons)
    if statistics:
        merged['statistics'] = statistics
    if catalogue.get('left_out'):
        merged['left_out'] = catalogue['left_out']
    return merged


def differences(catalogue, placed, icons):
    """What the calls say and the catalogue does not."""
    sections, statistics = catalogue.get('sections', {}), catalogue.get('statistics', {})
    wrong = [f'{item} is not at {number} in {place}' for item, number, places in placed for place in places
             if sections.get(place, {}).get(item) != number]
    return wrong + [f'{statistic} has no icon {icon}' for statistic, icon in icons if statistics.get(statistic) != icon]


def listing(names):
    return ', '.join(sorted(name.removeprefix('blackblock:') for name in names)) or 'none'


def main(arguments):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('old_mods', type=Path)
    parser.add_argument('modules', type=Path)
    parser.add_argument('--prefix', default='blackblock-')
    parser.add_argument('--write', action='store_true')
    options = parser.parse_args(arguments)
    modules = {name: options.modules / f'{options.prefix}{name}' for name in MODULES}
    owners = {item: name for name, module in modules.items() for item in items_of(module)}
    now = {name: ([], []) for name in MODULES}
    gone = []
    calls = numbers = 0
    for mod, (placed, icons, count) in read_old(options.old_mods).items():
        calls += count
        numbers += len(placed)
        print(f'{mod}: {count} calls for {len(placed)} items and {len(icons)} icons; '
              + ', '.join(f'{place} {many}' for place, many in Counter(place for entry in placed for place in entry[2]).items()))
        for entry in placed:
            if entry[0] in owners:
                now[owners[entry[0]]][0].append(entry)
            else:
                gone.append((mod, *entry))
        for statistic, icon in icons:
            now[mod][1].append((statistic, icon))
    taken = Counter(number for name in MODULES for _, number, _ in now[name][0])
    wrong = [f'{number} is taken {many} times' for number, many in taken.items() if many > 1]
    print(f'together: {calls} calls for {numbers} items, {numbers - len(gone)} of them in a module today')
    for name, module in modules.items():
        path = catalogue_path(module, name)
        catalogue = read_catalogue(path)
        if options.write:
            catalogue = merge(catalogue, *now[name])
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(json.dumps(catalogue, indent=2) + '\n', encoding='utf-8')
        wrong += [f'{name}: {line}' for line in differences(catalogue, *now[name])]
        old_items = {entry[0] for entry in now[name][0]}
        listed = {item for items in catalogue.get('sections', {}).values() for item in items}
        left_out = {item for items in catalogue.get('left_out', {}).values() for item in items}
        # Blocks without an item have a name as well, so only a server tells for certain which items are in no file.
        print(f'{name}: {len(listed)} items in its file, not in the calls: {listing(listed - old_items)}; left out: {len(left_out)}; '
              f'names in neither: {listing(items_of(module) - listed - left_out)}')
    for mod, item, number, places in gone:
        print(f'no module has {item} of {mod} ({number}, {", ".join(places)})')
    for line in wrong:
        print(f'WRONG {line}')
    return 1 if wrong else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
