package nl.djoleden.mc.cs.pack;

import java.util.LinkedHashMap;
import java.util.Map;

/** 16x16 pixel art for the weapon textures. Each character is one pixel, '.' is transparent. */
final class PackArt {

    private PackArt() {
    }

    static final Map<Character, Integer> PALETTE = new LinkedHashMap<>();
    static final Map<String, String[]> SPRITES = new LinkedHashMap<>();

    static {
        PALETTE.put('k', 0x16161A);
        PALETTE.put('d', 0x2E3238);
        PALETTE.put('g', 0x4A5058);
        PALETTE.put('l', 0x7A828A);
        PALETTE.put('h', 0xB0B8C0);
        PALETTE.put('w', 0x54341A);
        PALETTE.put('W', 0x84562C);
        PALETTE.put('V', 0xA8723E);
        PALETTE.put('o', 0x4E5C30);
        PALETTE.put('O', 0x708248);
        PALETTE.put('t', 0x967C52);
        PALETTE.put('T', 0xCCB280);
        PALETTE.put('r', 0xAA2626);
        PALETTE.put('R', 0xE6463C);
        PALETTE.put('y', 0xE6B428);
        PALETTE.put('G', 0xD6A830);
        PALETTE.put('b', 0x3C96DC);
        PALETTE.put('B', 0x96D2FA);
        PALETTE.put('f', 0xFF8A1E);
        PALETTE.put('F', 0xFFD250);
        PALETTE.put('n', 0x3A6E34);
        PALETTE.put('N', 0x609650);
        PALETTE.put('s', 0xC8C8C8);
        PALETTE.put('S', 0xF0F0F0);
        SPRITES.put("sidearm", new String[]{
                "................",
                "................",
                "................",
                "................",
                "...kkkkkkkkkkk..",
                "...khhhhhhhhhlk.",
                "...kllllllllllk.",
                "...kgggggggggggk",
                "...kkdddkkkkkkk.",
                "....kdddkgk.....",
                "....kdddkkk.....",
                "...kdddk........",
                "...kdddk........",
                "...kwwwk........",
                "...kkkkk........",
                "................",
        });
        SPRITES.put("desert_hawk", new String[]{
                "................",
                "................",
                "................",
                ".kkkkkkkkkkkkkk.",
                ".kTTTTTTTTTTTTTk",
                ".ktttttttttttttk",
                ".kgggggggggggglk",
                ".kkdddkkkkkkkkk.",
                "..kdddkGkk......",
                "..kdddk.k.......",
                ".kdddkkk........",
                ".kdddk..........",
                ".kwwwk..........",
                ".kwwwk..........",
                ".kkkkk..........",
                "................",
        });
        SPRITES.put("scattergun", new String[]{
                "................",
                "................",
                "................",
                "................",
                "................",
                "......kkkkkkkkkk",
                "kk...kllllllllhk",
                "kWkkkgggggggggdk",
                "kWWWVkddkVVVVVk.",
                "kWWWWkddkkkkkkk.",
                "kWWWkkkgk.......",
                "kWWk..kk........",
                "kkk.............",
                "................",
                "................",
                "................",
        });
        SPRITES.put("dragons_breath", new String[]{
                "................",
                "................",
                "................",
                "..........kk..F.",
                ".kkkkkkkkkhk.FfF",
                "krrrrRkllllkkFfF",
                "kRRRRRkgggggkfF.",
                "krrrrrkddkkkk.F.",
                "krrrrrk.kdk.....",
                ".kkkkkk.kddk....",
                "........kddk....",
                "........kkkk....",
                "................",
                "................",
                "................",
                "................",
        });
        SPRITES.put("carbine", new String[]{
                "................",
                "................",
                "................",
                "................",
                "........kkk.....",
                "kkkk...kkhkkkk..",
                "kOOkkkkllllllkkk",
                "kOOOgggggggggggk",
                "kOOOkddkdddkkkk.",
                "kOOkkddkkdk.....",
                "kkk..kk.kdk.....",
                ".........kdk....",
                ".........kkk....",
                "................",
                "................",
                "................",
        });
        SPRITES.put("vanguard", new String[]{
                "................",
                "................",
                "................",
                "................",
                "......kkkkk.....",
                "kkk...kgggk.....",
                "kTkkkkkkkkkkkkkk",
                "kTTTdddddddddddk",
                "kTTkdgkTTTTTkkk.",
                "kTkkkdkkTkkk....",
                "kkk..kk.kTTk....",
                "........kTTk....",
                ".........kTTk...",
                ".........kkkk...",
                "................",
                "................",
        });
        SPRITES.put("longshot", new String[]{
                "................",
                "................",
                "................",
                ".....kkkkkk.....",
                "....kbdddddk....",
                ".....kkkkkk.....",
                "kkk...kk.kk.....",
                "kgkkkkddddkkkkkk",
                "kgggggdddddddddk",
                "kggkddkgkkkkkkk.",
                "kgkk.kk.........",
                "kkk.............",
                "................",
                "................",
                "................",
                "................",
        });
        SPRITES.put("knife", new String[]{
                "................",
                "..............kk",
                ".............khk",
                "............khlk",
                "...........khlk.",
                "..........khlk..",
                ".........khlk...",
                "........khlk....",
                ".......khlk.....",
                "..kk..khlk......",
                "..kgkkhlk.......",
                "...kgdlk........",
                "....kwk.........",
                "...kwkgk........",
                "..kwk.kk........",
                "..kk............",
        });
        SPRITES.put("c4", new String[]{
                "................",
                "................",
                "................",
                "..kkkkkkkkkkkk..",
                ".kTTTkTTTTkTTTk.",
                ".kTtTkkkkkkTtTk.",
                ".kTtTkrRRrkTtTk.",
                ".kTtTkkkkkkTtTk.",
                ".kTtTkTTTTkTtTk.",
                ".kkkkkkkkkkkkkk.",
                ".kTTTkrrnnkTTTk.",
                ".kTtTk.r.nkTtTk.",
                ".kkkkkkkkkkkkkk.",
                "................",
                "................",
                "................",
        });
        SPRITES.put("he_grenade", new String[]{
                "................",
                "................",
                "........kk......",
                ".......kllk.kk..",
                "......kkkkkklk..",
                "......kgllkkk...",
                ".....kkkkkkk....",
                "....kNNnNNnNk...",
                "...kNnNNnNNnNk..",
                "...knnNnnNnnnk..",
                "...kNnNNnNNnNk..",
                "...knnNnnNnnnk..",
                "....knnnnnnnk...",
                ".....kkkkkkk....",
                "................",
                "................",
        });
        SPRITES.put("flashbang", new String[]{
                "................",
                "................",
                ".......kk.kk....",
                "......kllkkhk...",
                ".....kkkkkkk....",
                ".....kssssSk....",
                ".....kgggggk....",
                ".....kssssSk....",
                ".....kssssSk....",
                ".....kyyyyyk....",
                ".....kssssSk....",
                ".....kssssSk....",
                ".....kgggggk....",
                ".....kkkkkkk....",
                "................",
                "................",
        });
        SPRITES.put("smoke_grenade", new String[]{
                "................",
                "................",
                ".......kk.kk....",
                "......kllkkhk...",
                ".....kkkkkkk....",
                ".....kgglggk....",
                ".....kdddddk....",
                ".....kgglggk....",
                ".....kNNNNNk....",
                ".....kgglggk....",
                ".....kgglggk....",
                ".....kgglggk....",
                ".....kdddddk....",
                ".....kkkkkkk....",
                "................",
                "................",
        });
        SPRITES.put("defuse_kit", new String[]{
                "................",
                "................",
                "................",
                "......kkkk......",
                ".....kk..kk.....",
                "..kkkkkkkkkkkk..",
                "..kbbbbbbbbbbk..",
                "..kBbbbbbbbbbk..",
                "..kkkkkkkkkkkk..",
                "..kbbbbyybbbbk..",
                "..kbbbbyybbbbk..",
                "..kbbbbbbbbbbk..",
                "..kkkkkkkkkkkk..",
                "................",
                "................",
                "................",
        });
    }
}
