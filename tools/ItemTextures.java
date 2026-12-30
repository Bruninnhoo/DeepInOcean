import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the items' textures. Argument: folder of the textures. */
final class ItemTextures {
    private static final Map<Character, Integer> COLORS = Map.of('k', 0xFF2A1210, 'r', 0xFFB8362B, 'R', 0xFFD9554A, 'd', 0xFF7E231C, 'y', 0xFFE3B23A,
        'b', 0xFF2C7FB8, 'B', 0xFF5AA9DB, 'n', 0xFF173F5E, 'w', 0xFFECEFEA, 'g', 0xFFA9B4B4);
    /** Wood, stew and what is left of it. */
    private static final Map<Character, Integer> MORE = Map.of('o', 0xFF8A5A2E, 'O', 0xFFB47C42, 's', 0xFFC8702C, 'S', 0xFFE79A48, 'c', 0xFF1C1614, 'C', 0xFF3A2C26, 'v', 0xFF5F8A3A, 'h', 0xFF8F9694);

    private static final String[] OIL = {"................", ".........yy.....", "........kyyk....", "..kkkk..kkkk....", ".kRrrkkkkrrkk...", ".kRk.kRRrrrrrk..", ".kRkkRRrrrrrrdk.", ".kRrrRrwwwwrrdk.",
        "..kkkRrwyywrrdk.", "....kRrwyywrrdk.", "....kRrwwwwrrdk.", "....kRrrrrrrrdk.", "....kRrrrrrrddk.", "....kdddddddddk.", ".....kkkkkkkkk..", "................"};
    private static final String[] FILTER = {"................", ".....kkkkkk.....", "....kwwwwggk....", "....kwwwgggk....", "...nBbbbbbbbn...", "...nBbbbbbbbn...", "...nwwwwwwggn...", "...nwbwbwbwgn...",
        "...nwbwbwbwgn...", "...nwbwbwbwgn...", "...nwwwwwwggn...", "...nBbbbbbbbn...", "...nBbbbbbbbn...", "....kwwwgggk....", ".....kkkkkk.....", "................"};

    private static final String[] MOP = {".............oO.", "............oO..", "...........oO...", "..........oO....", ".........oO.....", "........oO......", ".......oO.......", "......oO........",
        "....ggoO........", "...gwwgg........", "..gwwgwwg.......", ".gwgwwgwg.......", ".wwgwgwwg.......", "gwgwwgwg........", "gwgwgwg.........", ".g.g.g.........."};
    private static final String[] RAKE = {".............oO.", "............oO..", "...........oO...", "..........oO....", ".........oO.....", "........oO......", ".......oO.......", "..k...oO........",
        ".kOk.oO.........", ".kOOkO..........", "..kOOk..........", "...kOOk.........", "....kOOk........", ".....kOOk.......", "......kkk.......", "................"};
    /** Letters s, S and v are the food: the burnt one swaps them. */
    private static final String[] STEW = {"................", ".....h...h......", "......h...h.....", ".....h...h......", "................", "...kkkkkkkkkk...", "..kSsSwwsSsvSk..", ".kSsvsSwwsSsSsk.",
        ".kwkkkkkkkkkkgk.", ".kwwwwwwwwwwggk.", "..kwwwwwwwwggk..", "..kwbbbbbbbbgk..", "...kwwwwwwggk...", "....kkkkkkkk....", "................", "................"};

    private static final String[] BOX = {"................", "................", "....nn...nn.....", "...nBBn.nBBn.n..", "..nBwBBnBwBBnBn.", "..nBBBBBBBBBBn..", ".kkkkkkkkkkkkkk.", ".kOOOOOOOOOOOOk.",
        ".kooooooooooook.", ".kkkkkkkkkkkkkk.", ".kOOOOOOOOOOOOk.", ".kooooooooooook.", ".kkkkkkkkkkkkkk.", ".kOOOOOOOOOOOOk.", ".kkkkkkkkkkkkkk.", "................"};

    /** Not a picture but four plates for its model: red, black, metal, and the label. */
    private static final String[] EXTINGUISHER = {"RrrrrrrdCccccccc", "RrrrrrrdCccccccc", "RrrrrrddCccccccc", "RRrrrrrdCccccccc", "RrrrrrrdCCcccccc", "RrrrrrrdCccccccc", "RrrrrdrdCccccccc", "RrrrrrrdCccccccc",
        "wggggggkwwwwwwww", "wgghggghwkkwkkww", "wggggghhwwwwwwww", "wggggghhwrrryyyw", "wgghggghwrrryyyw", "wggggghhwwwwwwww", "wggggghhwkkkkkww", "hhhhhhhkwwwwwwww"};

    public static void main(String[] args) throws Exception {
        paint(OIL, new File(args[0], "oil_can.png"));
        paint(FILTER, new File(args[0], "water_filter.png"));
        paint(BOX, new File(args[0], "fish_box.png"));
        paint(MOP, new File(args[0], "mop.png"));
        paint(RAKE, new File(args[0], "fish_rake.png"));
        paint(STEW, new File(args[0], "stew.png"));
        paint(EXTINGUISHER, new File(args[0], "fire_extinguisher.png"));
        paint(java.util.Arrays.stream(STEW).map(r -> r.replace('s', 'c').replace('S', 'C').replace('v', 'c').replace("ww" + "s", "ccc").replace("Cww", "CCc").replace('h', 'C')).toArray(String[]::new), new File(args[0], "burnt_stew.png"));
    }

    private static void paint(String[] rows, File file) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) img.setRGB(x, y, COLORS.getOrDefault(rows[y].charAt(x), MORE.getOrDefault(rows[y].charAt(x), 0)));
        ImageIO.write(img, "png", file);
    }
}
