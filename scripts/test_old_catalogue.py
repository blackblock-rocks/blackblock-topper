#!/usr/bin/env python3
"""Tests old_catalogue.py on a mod and a module of a few lines: python3 scripts/test_old_catalogue.py"""
import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import old_catalogue

CONTENT = '''
public class Things {
    public static final Item RUBY = BlackBlockCore.registerItem("ruby", Item::new,
            new Settings().maxCount(16));
    public static final StoolBlock LIGHT_BLUE_STOOL = createStool(DyeColor.LIGHT_BLUE);
    public static final BlockItem BENCH_ITEM;
    public static final Item GONE = BlackBlockCore.registerItem("gone");
    public static final Identifier SAT = BlackBlockCore.registerStatistic("blackblock:sat_down", StatFormat.DEFAULT);
    static { BENCH_ITEM = BlackBlockCore.registerBlockItem("bench", BENCH); }
}
'''
REGISTRY = '''
        // setCreativeScreenPlacement(Things.NOBODY, 1, CreativeTab.FOOD);
        BlackBlockTopper.setCreativeScreenPlacement(Things.RUBY, 30, CreativeTab.OTHER_ITEMS, CreativeTab.FOOD);
        BlackBlockTopper.setCreativeScreenPlacement(Things.LIGHT_BLUE_STOOL.asItem(),20, CreativeTab.FUNCTIONAL_BLOCKS);
        BlackBlockTopper.setCreativeScreenPlacement(Things.BENCH_ITEM, 10, CreativeTab.FUNCTIONAL_BLOCKS);;
        BlackBlockTopper.setCreativeScreenPlacement(Things.GONE, 40, CreativeTab.FOOD);
        for (int i = 0; i < Flags.IRON_FLAG_ITEMS.size(); i++)
            BlackBlockTopper.setCreativeScreenPlacement(Flags.IRON_FLAG_ITEMS.get(i), 679700 + i, CreativeTab.MINIGAME_ITEMS);
        BlackBlockTopper.setStatisticsScreenPlacement(Things.SAT, Items.OAK_LOG);
'''
HEADS = '''
        Mobhead ALLAY = create(EntityType.ALLAY);
        // Mobhead NOBODY = create(EntityType.NOBODY);
        Mobhead FOX = create(EntityType.FOX, FoxEntity.Variant.RED, null);
        Mobhead PARROT_GREY = create(EntityType.PARROT, ParrotEntity.Variant.GRAY, "grey");
        Mobhead BEE = createWithPredicate(EntityType.BEE, null, bee -> !bee.hasAngerTime());
        Mobhead BEE_ANGRY = createWithPredicate(EntityType.BEE, "angry", Angerable::hasAngerTime);
'''


class OldCatalogueTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        # A mod called tools is of an older version than the others and says nothing any more.
        for mod in ('cosmetics', 'tools'):
            source = self.root / f'old/blackblock-{mod}/src/main/java/rocks/blackblock/{mod}'
            (source / 'compat').mkdir(parents=True)
            (source / 'Things.java').write_text(CONTENT)
            (source / 'compat/TopperInfoRegistry.java').write_text(REGISTRY)
        self.module = self.root / 'new/blackblock-cosmetics'
        lang = self.module / 'src/main/resources/assets/blackblock/lang'
        lang.mkdir(parents=True)
        names = ['ruby', 'light_blue_stool', 'bench', 'novelty', *(f'{colour}_iron_flag' for colour in old_catalogue.COLOURS)]
        (lang / 'en_us.json').write_text(json.dumps({f'item.blackblock.{name}': name for name in names}))

    def run_script(self, *arguments):
        said = io.StringIO()
        with contextlib.redirect_stdout(said):
            code = old_catalogue.main([str(self.root / 'old'), str(self.root / 'new'), *arguments])
        return code, said.getvalue()

    def catalogue(self):
        return old_catalogue.catalogue_path(self.module, 'cosmetics')

    def test_writes_every_call_in_the_order_of_the_numbers(self):
        code, said = self.run_script('--write')
        self.assertEqual(code, 0, said)
        written = json.loads(self.catalogue().read_text())
        sections = written['sections']
        self.assertEqual(list(sections['functional_blocks'].items()), [('blackblock:bench', 10), ('blackblock:light_blue_stool', 20)])
        self.assertEqual(sections['food'], {'blackblock:ruby': 30})
        self.assertEqual(sections['other_items'], {'blackblock:ruby': 30})
        self.assertEqual(sections['minigame_items']['blackblock:pink_iron_flag'], 679715)
        self.assertEqual(written['statistics'], {'blackblock:sat_down': 'minecraft:oak_log'})
        self.assertIn('together: 5 calls for 20 items, 19 of them in a module today', said)
        self.assertIn('no module has blackblock:gone of cosmetics (40, food)', said)
        self.assertIn('names in neither: novelty', said)

    def test_keeps_what_was_added_by_hand(self):
        self.catalogue().parent.mkdir(parents=True)
        self.catalogue().write_text(json.dumps({'sections': {'food': {'blackblock:novelty': 35}}, 'left_out': {'For no reason.': ['blackblock:other']}}))
        self.run_script('--write')
        written = json.loads(self.catalogue().read_text())
        self.assertEqual(list(written['sections']['food'].items()), [('blackblock:ruby', 30), ('blackblock:novelty', 35)])
        self.assertEqual(written['left_out'], {'For no reason.': ['blackblock:other']})

    def test_finds_a_file_that_differs_from_the_calls(self):
        self.run_script('--write')
        written = json.loads(self.catalogue().read_text())
        written['sections']['functional_blocks']['blackblock:bench'] = 11
        del written['statistics']
        self.catalogue().write_text(json.dumps(written))
        code, said = self.run_script()
        self.assertEqual(code, 1)
        self.assertIn('WRONG cosmetics: blackblock:bench is not at 10 in functional_blocks', said)
        self.assertIn('WRONG cosmetics: blackblock:sat_down has no icon minecraft:oak_log', said)

    def test_finds_every_head(self):
        found = old_catalogue.heads(HEADS)
        helped = sum(len(looks) for looks in old_catalogue.HEADS_BY_HELPER.values())
        self.assertEqual(len(found), helped + 5)
        self.assertLessEqual({f'head_of_{name}' for name in ('allay', 'fox', 'parrot_grey', 'bee', 'bee_angry', 'wolf_ashen_tame', 'sheep_pink')}, found)

    def test_refuses_what_it_cannot_read(self):
        for expression in ('Things.NOBODY', 'somebody()'):
            with self.assertRaises(ValueError):
                old_catalogue.item_of(expression, {})


if __name__ == '__main__':
    unittest.main()
