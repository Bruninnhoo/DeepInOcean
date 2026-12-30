import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipModel.P;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Draws the ship to PNGs without the game. Args: texture to write, folder for the images. */
final class ModelPreview {
    private static final int W = 1600, H = 900, S = 2;
    private static BufferedImage tex;
    private static double[] depth;
    private static boolean cut, night;
    private static double dim = 1;
    private static final java.util.Map<ShipModel.Mesh, float[]> shades = new java.util.IdentityHashMap<>();
    private static int[] color;
    private static double ex, ey, ez, cy, sy, cp, sp, focal;

    public static void main(String[] args) throws Exception {
        tex = ShipTexture.paint();
        if (args.length < 4 || args[2].equals("0")) ImageIO.write(tex, "png", new File(args[0]));
        ShipModel m = new ShipModel();
        long from = System.nanoTime();
        dev.brunodev.ships.Shade shade = new dev.brunodev.ships.Shade(m.solids);
        for (ShipModel.Mesh part : new ShipModel.Mesh[] {m.hull, m.house, m.below}) shades.put(part, shade.of(part.quads));
        System.out.println("shade " + (System.nanoTime() - from) / 1000000 + " ms");
        System.out.println("quads " + m.hull.quads.size() + " + " + m.house.quads.size() + " + " + m.below.quads.size() + ", solids " + m.solids.size());
        // name, eye, target, field of view, 0 whole / 1 port half cut away
        Object[][] shots = {
            {"canto_proa", new P(3.6, 7.62, 17.6), new P(5.3, 7.2, 20), 70.0, 0}, {"escada_casco", new P(8.6, 3.2, -8.6), new P(6, 5.2, -8.6), 80.0, 0}, {"porta_peixe", new P(-1.85, 7.62, 8.4), new P(-1.85, 7.3, 11), 70.0, 41}, {"estibordo", new P(-46, 21, 46), new P(-1, 6, 2), 50.0, 0}, {"popa", new P(31, 21, -50), new P(0, 7, -4), 50.0, 0},
            {"corte", new P(56, 9, 2), new P(0, 7, 2), 58.0, 1}, {"conves", new P(4.4, 10.5, 17), new P(-1, 7, -5), 75.0, 0}, {"ponte", new P(0, 12.62, -15.3), new P(0, 11.7, 0), 80.0, 0},
            {"maquinas", new P(0, 2.62, -22.9), new P(0, 2.2, -12), 80.0, 0}, {"corredor", new P(0, 5.12, -23.2), new P(0, 4.8, -5), 75.0, 0}, {"disjuntores", new P(0, 5.12, -10.6), new P(0.05, 4.8, -4), 85.0, 0}, {"agua", new P(-0.3, 2.62, -10.6), new P(0.4, 2.1, -5), 85.0, 0},
            {"fabrica", new P(0, 5.12, 10.2), new P(0, 4.4, -3), 80.0, 0}, {"porao", new P(0, 2.62, 11), new P(0, 2.1, -3), 80.0, 0}, {"casa", new P(0, 7.62, -11.6), new P(0, 7.2, -23), 80.0, 0}, {"refeitorio", new P(1.1, 7.62, -11.7), new P(3, 6.7, -16), 85.0, 0},
            {"alcapao", new P(-3.6, 9.4, -7), new P(0.3, 5.8, -2.6), 65.0, 40}, {"cercado", new P(0.6, 9.6, 6.6), new P(-3, 6, 0), 75.0, 40}, {"cercado_popa", new P(-5.2, 8.6, -5.4), new P(-2.4, 6, -0.6), 75.0, 40}, {"rodos", new P(0.2, 7.62, 0.2), new P(-1.5, 6.6, 1.6), 65.0, 40}, {"alcapao_fechado", new P(-3.6, 9.4, -7), new P(0.3, 6, -2.6), 65.0, 0}, {"esteira", new P(0.1, 5.4, 11), new P(1.2, 4.2, 7.6), 80.0, 40}, {"esteira_inicio", new P(-0.6, 5.2, 0.6), new P(1.1, 4.7, -3.2), 85.0, 40},
            {"tanque", new P(-0.3, 2.75, 3.4), new P(1.6, 1.7, 7), 80.0, 40}, {"calha", new P(-0.4, 2.7, 11.2), new P(1.3, 1.9, 8.6), 75.0, 0}, {"tanque_fechado", new P(-0.3, 2.75, 9.6), new P(1.6, 1.7, 6), 80.0, 0}, {"portas_fora", new P(-2.8, 7.7, -7.2), new P(0, 7.1, -11.5), 75.0, 41}, {"portas_dentro", new P(0.1, 7.62, -20.5), new P(0, 7, -12), 80.0, 41}, {"porta_aberta", new P(-2.4, 7.7, -7.8), new P(0, 7.1, -11.5), 75.0, 0},
            {"escada_fabrica", new P(0.2, 8, 7.6), new P(-1.9, 7, 11), 70.0, 41}, {"porta_estanque", new P(0, 2.62, 0.2), new P(0, 2.1, -6), 75.0, 41}, {"cordas", new P(-2.6, 8, 7.6), new P(-4.9, 6.1, 4.7), 65.0, 0}, {"boia", new P(-3.2, 7.7, 0.6), new P(-6, 6.8, -1.4), 60.0, 0}, {"guincho", new P(0.2, 7.9, 5), new P(2.1, 6.6, 2.7), 65.0, 0}, {"bote", new P(1.4, 9.2, 7.6), new P(3.8, 6.8, 12), 65.0, 0}, {"rede", new P(-1.4, 8.4, 7.4), new P(-4.2, 6.2, 10), 65.0, 0}, {"meadas", new P(-0.6, 7.62, 16.6), new P(0.2, 7.2, 20), 75.0, 0}, {"pneus", new P(-9.5, 7.2, 5.6), new P(-6, 5, 8.4), 65.0, 0}, {"rolo", new P(-2.6, 8.4, -3.9), new P(-1.2, 6.9, -6.8), 70.0, 0}, {"amarras", new P(0.6, 9.7, 27.6), new P(2.2, 8.1, 25.4), 75.0, 0}, {"cabeco", new P(-2.4, 7.6, 19.2), new P(-4, 6.3, 18), 65.0, 0}, {"ventilador", new P(-0.4, 9.5, 21), new P(-2.6, 8.5, 22.6), 70.0, 0},
            {"trava", new P(-3, 8.4, 9), new P(-5.6, 6.8, 5), 70.0, 0}, {"deposito", new P(2, 7.62, -21), new P(2.5, 7.1, -23.6), 85.0, 0}, {"controle", new P(1.2, 5.12, -15.4), new P(3.8, 4.4, -12.5), 85.0, 0}, {"cabine", new P(-1.1, 10.12, -14.2), new P(-3.4, 9.2, -16.6), 90.0, 0},
            {"cadeiras", new P(1.05, 7.5, -12.2), new P(1.9, 6.45, -14.2), 80.0, 0}, {"cadeiras2", new P(3.9, 7.62, -11.8), new P(2.9, 6.5, -14), 80.0, 0}, {"banco", new P(-1.2, 12.5, -14.2), new P(-2.9, 11.3, -14.8), 80.0, 0}, {"tombo", new P(-4.6, 7.7, -3.4), new P(-1.6, 6.3, 0.4), 75.0, 3}, {"tombo2", new P(0, 7.6, -12.2), new P(0, 6.3, -16), 80.0, 3}, {"mar_calmo", new P(-46, 13, 46), new P(-1, 5, 2), 60.0, 13}, {"mar_bravo", new P(-46, 13, 46), new P(-1, 5, 2), 60.0, 20}, {"ondao", new P(-34, 12, 40), new P(8, 5, 4), 70.0, 30}, {"ondao_conves", new P(-2.5, 7.62, 9.5), new P(8, 7.6, 12), 80.0, 30}, {"noite_quina", new P(5.6, 10.3, -10.2), new P(3.4, 9.8, -13), 75.0, 2}, {"noite_porta", new P(-1.5, 7.6, -8.4), new P(0, 7.2, -12), 80.0, 2}, {"noite_cozinha", new P(-1.2, 7.62, -13.2), new P(-4, 6.8, -12.4), 95.0, 2},
            {"vazamento", new P(0.35, 2.62, -4.9), new P(-0.35, 1.9, -8.6), 80.0, 4}, {"vazamento_popa", new P(0, 2.62, -19.6), new P(0, 1.8, -24), 80.0, 4}, {"vazamento_proa", new P(0, 2.62, 14.5), new P(0, 1.9, 20), 80.0, 5}, {"bomba", new P(-2.3, 2.62, -10.8), new P(-4, 1.8, -11.4), 90.0, 0}, {"chapas", new P(2.4, 7.62, -19.6), new P(1, 6.6, -22), 85.0, 5},
            {"proa", new P(-19, 10.5, 41), new P(-2, 6.6, 25), 50.0, 0}, {"portico", new P(5.2, 9.6, -36), new P(0, 8, -24), 70.0, 0}, {"asa", new P(-3.95, 12.62, -11.9), new P(-5.4, 11.2, -16.5), 85.0, 0}, {"guincho_ancora", new P(2.6, 10, 20.6), new P(0, 8.3, 25), 75.0, 0}, {"boia", new P(-3.1, 7.62, -2.6), new P(-5.5, 6.55, -1.1), 65.0, 0}, {"resgate", new P(-4.3, 8.6, -0.6), new P(-10, 4.6, 1.2), 80.0, 13}, {"carranca", new P(-2.9, 7.7, 4.4), new P(-4.5, 7, 2.4), 70.0, 10}, {"carranca_noite", new P(-3.2, 7.62, 5.2), new P(-4.4, 7.2, 2.4), 75.0, 11}, {"caixotes", new P(-4.6, 8.3, 0.2), new P(-1.8, 6.3, 3.3), 75.0, 0}, {"freezer", new P(0.5, 5.12, 7.3), new P(-1.6, 4.5, 9.6), 85.0, 0}, {"laco_corrente", new P(3.7, 9.8, 23), new P(1.7, 8, 26.2), 75.0, 0}, {"laco_cabo", new P(-0.6, 8.2, 2.4), new P(-4.6, 6, 5), 75.0, 0}, {"ancora", new P(-17, 7, 41), new P(-3, 3, 27), 60.0, 9}, {"amurada", new P(2.6, 7.62, 6), new P(5.6, 6.5, 13), 80.0, 0},
            {"atum", new P(-1, 7.9, 0.9), new P(-3.4, 6.1, 3.2), 70.0, 6}, {"atum_carregado", new P(-3.2, 8.4, -0.4), new P(0.2, 6.4, -4), 75.0, 6},
            {"cozinha", new P(-1.5, 7.62, -13), new P(-3.8, 6.9, -14.9), 75.0, 7}, {"panela_caida", new P(-1.6, 7.62, -13.2), new P(-3, 6.2, -14.6), 75.0, 8}, {"banheiro", new P(-0.95, 7.62, -22.4), new P(-3, 6.4, -23.1), 85.0, 7}, {"banheiro_porta", new P(0.45, 7.62, -19.4), new P(-0.7, 7, -22.2), 80.0, 8},
            {"gaivota", new P(-0.6, 7.1, 6.2), new P(0.6, 6.3, 4.4), 60.0, 7}, {"conves_molhado", new P(-4.4, 8.2, -4), new P(-1.5, 6, 2), 80.0, 7}, {"esfregao", new P(-3.6, 7.62, -7.6), new P(-2.6, 6.6, -10.8), 75.0, 7},
            {"escuro_conves", new P(0, 7.62, -9.8), new P(-0.4, 7.2, 12), 85.0, 50}, {"escuro_ponte", new P(-0.55, 12.62, -15.2), new P(-0.35, 11.6, 0), 85.0, 50}, {"escuro_popa", new P(0.6, 10.2, 20.8), new P(-0.6, 7.2, -10), 80.0, 50}, {"escuro_mar", new P(-40, 9, 50), new P(-2, 7, 4), 60.0, 50}, {"escuro_apagao", new P(0, 7.62, -9.8), new P(-0.4, 7.2, 12), 85.0, 51},
            {"escuro_maquinas", new P(0, 2.62, -22.9), new P(0, 2.2, -12), 80.0, 50}, {"escuro_corredor", new P(0, 5.12, -23.2), new P(0, 4.8, -5), 75.0, 50}, {"escuro_fabrica", new P(0, 5.12, 10.2), new P(0, 4.4, -3), 80.0, 50}, {"escuro_porao", new P(0, 2.62, 11), new P(0, 2.1, -3), 80.0, 50}, {"escuro_porao_apagao", new P(0, 2.62, 11), new P(0, 2.1, -3), 80.0, 51}, {"escuro_eletrica", new P(0, 5.12, -10.6), new P(0.05, 4.8, -4), 85.0, 50}, {"escuro_casa", new P(0, 7.62, -11.6), new P(0, 7.2, -23), 80.0, 50}, {"escuro_controle", new P(1.2, 5.12, -15.4), new P(3.8, 4.4, -12.5), 85.0, 50}, {"escuro_cozinha", new P(-1.2, 7.62, -13.2), new P(-4, 6.8, -12.4), 95.0, 50},
            {"lanternas", new P(0.45, 7.62, -12.9), new P(-0.55, 7.35, -11.75), 70.0, 0}, {"lanterna_apagao", new P(2.6, 7.62, -5), new P(-1.4, 6.4, 8), 85.0, 52}, {"lanterna_porao", new P(0, 2.62, 11), new P(0, 2.1, -3), 80.0, 52}, {"lanterna_corredor", new P(0, 5.12, -23.2), new P(0, 4.8, -5), 75.0, 52}, {"lanterna_mar", new P(4.6, 7.62, 4), new P(13, 3.4, 9), 80.0, 52}, {"lanterna_noite", new P(0.4, 7.62, 15), new P(-0.4, 7, -10), 80.0, 53},
            {"fogo", new P(61.6, 31.3, 2.6), new P(60.3, 30.45, 0), 55.0, 108}, {"fogo_cozinha", new P(-1.3, 7.62, -17.6), new P(-2.8, 6.4, -14.6), 85.0, 109}, {"fogo_maquinas", new P(-0.2, 2.62, -18.2), new P(0.7, 1.3, -14.4), 80.0, 110}, {"extintor_ponte", new P(-1.6, 12.62, -15.6), new P(-3, 11.6, -17.2), 60.0, 0}, {"extintor_corredor", new P(0, 5.1, -21.6), new P(0, 4.3, -24), 60.0, 0},
            {"pedra", new P(16, 9, 36), new P(-2, 6.5, 62), 70.0, 75}, {"nevoeiro_proa", new P(0.8, 9.9, 29.6), new P(0, 6, 60), 80.0, 76}, {"nevoeiro_leme", new P(0, 12.62, -15), new P(0, 9.5, 20), 80.0, 77},
            {"intruso", new P(60.4, 31.4, 3.9), new P(60.1, 30.3, 0), 50.0, 73}, {"intruso_lado", new P(63.2, 30.9, 2.2), new P(60.6, 30.25, 0), 50.0, 73}, {"intruso_cara", new P(60.0, 30.5, 2.2), new P(60.2, 30.15, 0), 45.0, 73}, {"mergulhador", new P(61.3, 31.65, 2.6), new P(60, 31.05, 0), 55.0, 103}, {"mergulhador_lado", new P(62.9, 31.4, -1.0), new P(60, 31.0, 0), 50.0, 103}, {"mergulhador_cara", new P(60.35, 31.7, 1.25), new P(60, 31.72, 0.2), 45.0, 103}, {"mergulhador_suga", new P(62.2, 31.8, 1.7), new P(60, 31.3, 0.4), 50.0, 104}, {"mergulhador_valvula", new P(-0.1, 2.62, -12.9), new P(1.5, 1.9, -10.4), 70.0, 105}, {"mergulhador_corredor", new P(0.1, 7.62, -12.2), new P(0, 7.1, -17), 70.0, 106}, {"mergulhador_conves", new P(1.6, 7.62, 10.6), new P(-0.6, 6.7, 6.6), 75.0, 107}, {"pescador_isca", new P(-1.6, 7.62, 7.6), new P(-4.6, 6, 5), 75.0, 100}, {"pescador_borda", new P(1.6, 7.62, 4.2), new P(4.7, 6.4, 6.9), 75.0, 102}, {"pescador_fundo", new P(-6.4, -1.0, 8.2), new P(-8.0, -1.0, 5), 80.0, 100}, {"pescador_perto", new P(61.9, 31.0, 1.2), new P(60.1, 30.75, 0), 65.0, 101}, {"pescador_lado", new P(62.6, 31.4, -3.4), new P(60.4, 30.6, 0), 60.0, 101}, {"porta0", new P(0.45, 7.62, -17.80), new P(-0.60, 7.05, -19.50), 80.0, 90}, {"porta1", new P(-0.45, 7.62, -12.70), new P(0.60, 7.05, -14.40), 80.0, 91}, {"porta2", new P(0.45, 10.12, -16.90), new P(-0.60, 9.55, -18.60), 80.0, 92}, {"porta3", new P(-0.45, 10.12, -13.60), new P(0.60, 9.55, -15.30), 80.0, 93}, {"porta4", new P(1.80, 5.12, -12.42), new P(2.60, 4.55, -10.12), 80.0, 94}, {"porta5", new P(-2.80, 5.12, -7.58), new P(-3.60, 4.55, -9.88), 80.0, 95}, {"porta6", new P(1.90, 2.62, -12.42), new P(2.70, 2.05, -10.12), 80.0, 96}, {"porta7", new P(2.80, 2.62, -7.58), new P(3.60, 2.05, -9.88), 80.0, 97}, {"porta_boca", new P(0.42, 7.62, -18.2), new P(-0.6, 7.0, -19.5), 85.0, 98}, {"porta_boca_frente", new P(60.9, 31.6, 2.6), new P(60, 31.0, 0), 50.0, 99}, {"carga", new P(2.4, 7.7, 9.0), new P(4.95, 6.4, 8.5), 65.0, 80}, {"carga_solta", new P(-2.35, 7.9, 10.9), new P(-3.6, 6.2, 13.6), 75.0, 80}, {"caranguejo", new P(60.6, 32.3, 2.6), new P(60.6, 30.2, 0.1), 45.0, 78}, {"caranguejo_lado", new P(62.8, 30.5, 1.7), new P(60.4, 30.2, 0), 40.0, 78}, {"caranguejo_conves", new P(1.4, 7.62, 6.4), new P(-1.2, 6, 3), 70.0, 79}, {"intruso_conves", new P(-1.2, 7.62, 5.6), new P(-3.4, 6.2, 1.2), 70.0, 74},
            {"olho", new P(60.8, 31.2, 5), new P(60, 30.1, 0), 50.0, 69}, {"olho_lado", new P(64, 31, 1.6), new P(60, 30.1, 0), 50.0, 69}, {"olho_mar", new P(1.2, 12.7, -11.9), new P(17, 6, 32), 50.0, 70}, {"olho_perto", new P(3.9, 7.62, 8), new P(13.3, 5.6, 25.5), 60.0, 72}, {"olho_fecha", new P(60.8, 31.2, 5), new P(60, 30.1, 0), 50.0, 71},
            {"coisa", new P(-0.25, 2.5, 9.6), new P(0, 2.1, 6.9), 72.0, 60}, {"coisa_lado", new P(-1.1, 2.7, 8.6), new P(0, 2.2, 6.7), 80.0, 60}, {"coisa_teto", new P(0.3, 1.9, 10), new P(0, 2.5, 6.6), 70.0, 61}, {"coisa_corpo", new P(59.6, 31.5, 4.4), new P(61.1, 31, 0), 50.0, 68}, {"coisa_cara", new P(60.3, 31.8, 2.1), new P(60, 31.6, 0.3), 48.0, 68}, {"coisa_perfil", new P(66, 31.5, -1.6), new P(61.3, 30.9, 0), 42.0, 68}, {"boca", new P(3.4, 9, -8), new P(18, 9, 8), 85.0, 63}, {"boca_longe", new P(-16, 22, -34), new P(16, 8, 8), 60.0, 63}, {"grande", new P(-1.5, 8, -5), new P(9, 8.6, 2.5), 90.0, 62}, {"grande_longe", new P(20, 17, 46), new P(20, 6, 2), 65.0, 62}, {"grande_vem", new P(4.6, 7.9, -2), new P(30, 6, 3), 75.0, 66},
            {"grande_lado", new P(112, 36, 12), new P(60, 30, 0), 80.0, 42}, {"grande_cabeca", new P(78, 38, 46), new P(61, 31, 22), 60.0, 42}, {"grande_aberto", new P(76, 33, 52), new P(60, 30, 20), 65.0, 43}, {"grande_cima", new P(66, 80, 2), new P(60, 30, 0), 85.0, 42}, {"tubarao", new P(65, 31.6, 6), new P(60, 30.8, 1.6), 62.0, 44}, {"tubarao_lado", new P(67, 30.6, 1.5), new P(60, 30.7, 1.4), 62.0, 44}, {"tubarao_barbatana", new P(5, 7.7, 0), new P(16, 3.4, 5), 60.0, 44}, {"chave_luzes", new P(-1.6, 12.7, -14.6), new P(-3.1, 12.3, -14.42), 70.0, 0}, {"ponte_popa", new P(2.7, 12.75, -13.7), new P(-1.6, 11.6, -17.6), 85.0, 0}, {"ponte_proa", new P(-2.7, 12.75, -17.4), new P(1.4, 11.7, -12.8), 85.0, 0}, {"ponte_bombordo", new P(-2.7, 12.7, -13.8), new P(2.6, 11.5, -17.3), 85.0, 0},
            {"acelerador", new P(-0.2, 12.75, -15.5), new P(-0.8, 11.95, -13.8), 70.0, 0}, {"acelerador_lado", new P(-2.7, 12.6, -14.9), new P(-0.8, 11.9, -13.8), 65.0, 0},
            {"noite_cama", new P(1.1, 10.12, -14.6), new P(2.6, 9.1, -12.6), 85.0, 2}, {"noite_cama2", new P(-1, 10.12, -14.6), new P(-2.9, 9.1, -12.6), 85.0, 2}, {"tubos", new P(0.5, 2.62, -20.6), new P(-3.2, 2.8, -15), 85.0, 0}, {"tubos2", new P(0.3, 5.1, -20), new P(-0.45, 5.4, -17), 80.0, 0}};
        // Optional: which part of the pictures, out of how many, so that several can run at once
        int part = args.length > 3 ? Integer.parseInt(args[2]) : 0, parts = args.length > 3 ? Integer.parseInt(args[3]) : 1;
        java.util.List<String> only = args.length > 4 ? java.util.List.of(args[4].split(",")) : null;
        if (only != null) shots = java.util.Arrays.stream(shots).filter(s -> only.contains((String) s[0])).toArray(Object[][]::new);
        for (int i = part; i < shots.length; i += parts) {
            Object[] s = shots[i];
            cut = (int) s[4] == 1;
            night = (int) s[4] == 2 || (int) s[4] == 11;
            haunt = (int) s[4] >= 60 ? (int) s[4] - 59 : (int) s[4] == 42 ? 5 : (int) s[4] == 43 ? 6 : (int) s[4] == 44 ? 8 : 0;
            idol = (int) s[4] == 10 || (int) s[4] == 11;
            fallen = (int) s[4] == 3;
            caught = (int) s[4] == 6;
            antics = (int) s[4] == 7 ? 1 : (int) s[4] == 8 ? 2 : 0;
            flooded = (int) s[4] == 4 ? 0.55 : (int) s[4] == 5 ? 0.2 : 0;
            anchored = (int) s[4] == 9;
            dark = (int) s[4] >= 50 && (int) s[4] != 75;
            power = (int) s[4] == 51 || (int) s[4] == 52 ? 0 : 1;
            torch = (int) s[4] >= 52 && (int) s[4] < 75;
            open = (int) s[4] == 40;
            shut = (int) s[4] == 41;
            sea = haunt == 0 && (int) s[4] >= 12 && (int) s[4] < 40 ? (int) s[4] : 0;
            draw(m, (P) s[1], (P) s[2], (double) s[3]);
            ImageIO.write(image(), "png", new File(args[1], s[0] + ".png"));
        }
    }

    private static void draw(ShipModel m, P eye, P at, double fov) {
        depth = new double[W * S * H * S];
        java.util.Arrays.fill(depth, 1e9);
        color = new int[depth.length];
        ex = eye.x(); ey = eye.y(); ez = eye.z();
        double dx = at.x() - ex, dy = at.y() - ey, dz = at.z() - ez, h = Math.hypot(dx, dz);
        double yaw = Math.atan2(dx, dz), pitch = Math.atan2(dy, h);
        cy = Math.cos(yaw); sy = Math.sin(yaw); cp = Math.cos(pitch); sp = Math.sin(pitch);
        focal = W * S / 2.0 / Math.tan(Math.toRadians(fov) / 2);
        P o = new P(0, 0, 0);
        if (dark && lamps == null) {
            lamps = new dev.brunodev.ships.Lamps(m);
            for (ShipModel.Mesh part : new ShipModel.Mesh[] {m.hull, m.house, m.below}) {
                lit.put(part, lamps.of(part.quads, false));
                beams.put(part, lamps.of(part.quads, true));
            }
            System.out.println("lamps " + lamps.all().size());
        }
        below = m.below;
        hull = m.hull;
        for (ShipModel.P e : ShipModel.EXTINGUISHERS) mesh(m.extinguisher, e, 1);
        for (ShipModel.P light : ShipModel.LIGHTS) mesh(m.greenLamp, light, 1);
        for (ShipModel.P light : ShipModel.ALARMS) mesh(light.y() > ShipModel.BRIDGE ? m.alarmLamp : m.redLamp, light, 1);
        for (ShipModel.Mesh part : new ShipModel.Mesh[] {m.hull, m.house, m.below}) {
            dim = !night ? 1 : part == m.hull ? 0.3 : 0.8;   // at night only the rooms have light, as in the game
            mesh(part, o, 1);
        }
        if (flooded > 0) {
            mesh(ShipModel.flood(flooded, 40), o, 1);
            for (int i = 0; i < 3; i++) {
                ShipModel.Leak l = ShipModel.LEAKS.get(i);
                boolean side = l.out().x() != 0;
                if (flooded > 0.5) for (int k = 0; k < 3; k++) placed(m.jet, new P(l.at().x() + l.out().x() * k * 0.75, l.at().y() - k * k * 0.12, l.at().z() + l.out().z() * k * 0.75), Math.atan2(l.out().x(), l.out().z()), 1 + k * 0.6);
                else placed(m.plate, new P(l.at().x() + l.out().x() * 0.05, l.at().y(), l.at().z() + l.out().z() * 0.05), side ? 0 : Math.PI / 2, 1);
            }
            if (flooded > 0.5) placed(m.plate, new P(0.2, 1.85, -6.6), 0.15, 1);
            else placed(m.plate, new P(2.3, 6.85, -20.9), 0.4, 1);
        }
        if (caught) {
            ShipModel.Mesh flat = new ShipModel.Mesh();
            for (ShipModel.Quad q : m.tuna.quads) flat.quads.add(new ShipModel.Quad(roll(q.a()), roll(q.b()), roll(q.c()), roll(q.d()), q.uv(), roll(q.normal()), q.glows()));
            placed(flat, new P(-3.4, 6.2, 3.2), 1.1, 1);
            placed(m.tuna, new P(0, 6.85, -4.8), 1.4, 1);
        }
        mesh(open ? tilted(m.lid, -75) : m.lid, ShipModel.LID_AT, 1);
        for (int s = -1; s <= 1; s += 2) placed(tilted(m.hatch, open || caught ? -192 : 0), new P(0, ShipModel.DECK + 0.4, s < 0 ? ShipModel.HATCH_FROM : ShipModel.HATCH_TO), -s * Math.PI / 2, 1);
        for (int i = 0; i < ShipModel.DOORS.size(); i++) {
            ShipModel.Door d = ShipModel.DOORS.get(i);
            double turn = Math.toRadians(shut ? d.shut() : d.open());
            P g = d.grip(), hinge = d.hinge();
            placed(m.leaves.get(i), hinge, turn, 1);
            placed(d.steel() ? m.doorWheel : m.doorLever, new P(hinge.x() + g.z() * Math.sin(turn), hinge.y() + g.y(), hinge.z() + g.z() * Math.cos(turn)), turn, 1);
        }
        antics(m);
        if (fallen) for (int i = 0; i < 5; i++) mesh(crew(m, i), o, 1);
        dim = night ? 0.3 : 1;
        mesh(m.wheel, ShipModel.WHEEL_AT, 1);
        mesh(m.lever, ShipModel.LEVER_AT, 1);
        ShipModel.Mesh card = new ShipModel.Mesh();
        double lean = Math.toRadians(ShipModel.CARD_TILT), lc = Math.cos(lean), ls = Math.sin(lean);
        card.copy(m.card, q -> new P(q.x(), q.y() * lc - q.z() * ls, q.y() * ls + q.z() * lc), new P(0, 0, 0));
        mesh(card, ShipModel.CARD_AT, 1);
        mesh(m.drum, ShipModel.DRUM_AT, 1);
        mesh(m.radar, ShipModel.RADAR_AT, 1);
        mesh(m.windlass, ShipModel.WINDLASS_AT, 1);
        mesh(m.stowed.get(1), o, 1);
        if (!anchored) mesh(m.stowed.get(0), o, 1);
        else {
            P from = new P(-ShipModel.HAWSE.x() - 0.12, ShipModel.HAWSE.y(), ShipModel.HAWSE.z());
            for (int i = 0; i < 3; i++) mesh(m.chain, new P(from.x(), from.y() - i, from.z()), 1);
            mesh(m.anchor, new P(from.x(), from.y() - 3, from.z()), 1);
        }
        P top = ShipModel.BOOM_TIP;
        double line = 3;
        for (int i = 0; i < line; i++) mesh(m.rope, new P(top.x(), top.y() - i, top.z()), 1);
        mesh(m.net, new P(top.x(), top.y() - line, top.z()), 1);
        mesh(m.catchBall, new P(top.x(), top.y() - line - 0.95, top.z()), 1);
        mesh(m.binFish, new P(ShipModel.BIN_AT.x(), ShipModel.BIN_AT.y() + 0.6, ShipModel.BIN_AT.z()), 1);
        // As full as after a good haul, the last one less so
        for (int i = 0; i < 3; i++) placed(m.piles.get(3 - i), new P(ShipModel.boxAt(i).x(), ShipModel.DECK, ShipModel.boxAt(i).z()), i == 1 ? Math.PI : 0, 1);
        placed(m.boxFish, new P(ShipModel.boxAt(3).x(), ShipModel.boxAt(3).y() + 0.22, ShipModel.boxAt(3).z()), Math.PI / 2, 1);
        for (int k = 0; k < 7; k++) placed(tilted(m.minnow, 90), new P(1.3 + (k * 37 % 5 - 2) * 0.1, ShipModel.TWEEN + 0.97, -1.6 + k * 1.35), k * 1.3, 1);
        placed(sideways(m.ring), ShipModel.buoyAt(1), 0, 1);
        if (sea != 13) placed(sideways(m.ring), ShipModel.buoyAt(0), 0, 1);
        else {
            P from = new P(-6.1, 7.08, -1.2), to = new P(-12.5, 3.6, 2.4);
            placed(m.ring, to, 0.3, 1);
            for (int i = 0; i < 40; i++) {
                double t = i / 40.0;
                mesh(m.rope, new P(from.x() + (to.x() - from.x()) * t, from.y() + (to.y() - from.y()) * t - 3 * t * (1 - t), from.z() + (to.z() - from.z()) * t), 0.6);
            }
        }
        haunt(m);
        if (idol) {
            P spot = new P(-4.5, ShipModel.DECK, 2.4);
            placed(m.carranca, spot, 0.6, 1);
            if (night) placed(m.stare, spot, 0.6, 1);
        }
        if (sea > 0) sea(m); else water();
        if (haunt == 17) mist(14, 56, 0x212424);
        if (haunt == 18) mist(4, 15, 0x2E2F2D);
    }

    /** 1: everything in its place, and the gull on the deck; 2: the pan on the floor and the toilet shut. */
    private static int antics;

    private static void antics(ShipModel m) {
        boolean mess = antics == 2;
        placed(m.door, ShipModel.DOOR_AT, mess ? 0 : Math.PI / 2, 1);
        ShipModel.Mesh pan = new ShipModel.Mesh();
        for (ShipModel.Quad q : m.pan.quads) pan.quads.add(!mess ? q : new ShipModel.Quad(tip(q.a()), tip(q.b()), tip(q.c()), tip(q.d()), q.uv(), tip(q.normal()), q.glows()));
        P at = mess ? new P(-2.9, ShipModel.DECK + 0.24, -14.4) : new P(-3.75, ShipModel.STOVE_TOP, -14.9);
        mesh(pan, at, 1);
        if (antics == 0) return;
        if (!mess) mesh(m.stew, at, 1);
        double[][] spots = {{-2.7, -14.4, 1.6, 1}, {-1.3, -22.2, 1.2, 0}, {-1.5, 0.5, 1.8, 0}, {-2.8, 1.6, 1.2, 1}, {0.2, -1, 1, 2}, {1.5, 3, 1.4, 0}};
        for (double[] s : spots) placed(m.stains.get((int) s[3]), new P(s[0], ShipModel.DECK + (s[1] < -11 ? 0.055 : 0.02), s[1]), s[0] * 3, s[2]);
        P gull = new P(0.6, ShipModel.DECK, 4.4);
        placed(m.gull, gull, -2.2, 1);
        for (int s = -1; s <= 1; s += 2) {
            double c = Math.cos(-2.2), n = Math.sin(-2.2), x = s * 0.11, z = 0.02;
            placed(m.wing, new P(gull.x() + x * c + z * n, gull.y() + 0.31, gull.z() - x * n + z * c), -2.2 + Math.toRadians(s > 0 ? 82 : 98), 1);
        }
    }

    private static P tip(P p) {
        return new P(p.y(), -p.x(), p.z());
    }

    /** Lying on its side, like the game draws it. */
    private static P roll(P p) {
        return new P(-p.y(), p.x(), p.z());
    }

    /** The hatch and the tank; all doors. */
    private static boolean open, shut;

    /** Turned around the axis along the ship. */
    private static ShipModel.Mesh tilted(ShipModel.Mesh mesh, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        ShipModel.Mesh turned = new ShipModel.Mesh();
        turned.copy(mesh, p -> new P(p.x() * c - p.y() * s, p.x() * s + p.y() * c, p.z()), new P(0, 0, 0));
        return turned;
    }

    /** 1 and 2: the thing in the hold; 3: the one under the ship. */
    private static int haunt;

    /** 3: its jaws over the rail; 4: straight up out of the water; 5: all of it, high and dry; 6: that with its mouth open; 7: on its way. */
    private static double own;

    /** Two of them high and dry: one with its mouth open. */
    private static void sharks() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/shark.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        var body = new dev.brunodev.ships.SharkBody();
        placed(body.pose(0, 1), new P(60, 30, 0), 0.9, 1);
        placed(body.pose(1, 2.5), new P(60, 31.6, 3.4), 0.1, 1);
        placed(body.pose(0, 4), new P(15, ShipModel.DRAFT - 0.55, 4), 2, 1);
        tex = ship;
    }

    private static void leviathan() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/leviathan.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        ShipModel.Mesh body = new dev.brunodev.ships.Leviathan().pose(haunt == 5 ? 0 : haunt == 7 ? 0.6 : 1, 1), turned = new ShipModel.Mesh();
        double size = dev.brunodev.ships.Leviathan.SIZE, snout = dev.brunodev.ships.Leviathan.SNOUT, pitch = Math.toRadians(haunt == 4 ? 90 : haunt == 5 || haunt == 6 ? 0 : 7), yaw = Math.toRadians(haunt == 4 ? 0 : haunt >= 5 && haunt < 7 ? 0 : -90);
        P at = haunt == 3 ? new P(41, ShipModel.DRAFT + 0.6, 2) : haunt == 4 ? new P(19, ShipModel.DRAFT + 15 - snout, 8) : haunt == 7 ? new P(58, ShipModel.DRAFT - 0.5, 2) : new P(60, 30, 0);
        java.util.function.UnaryOperator<P> turn = p -> {
            double y = p.y() * Math.cos(pitch) + p.z() * Math.sin(pitch), z = -p.y() * Math.sin(pitch) + p.z() * Math.cos(pitch);
            return new P(p.x() * Math.cos(yaw) + z * Math.sin(yaw), y, -p.x() * Math.sin(yaw) + z * Math.cos(yaw));
        };
        turned.copy(body, turn, new P(0, 0, 0));
        own = 9;
        mesh(turned, at, size);
        own = 0;
        tex = ship;
    }

    /** 10: high and dry; 11: in the sea before the bow; 12: almost shut. */
    private static void olho() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/olho.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        own = 9;
        ShipModel.Mesh body = new dev.brunodev.ships.OlhoBody().pose(haunt == 12 ? 0.25 : 1, haunt == 11 ? 0.15 : 0.15, 40), deep = new ShipModel.Mesh();
        deep.copy(body, p -> new P(p.x(), p.y(), p.z() * 5), new P(0, 0, 0));
        if (haunt == 11) placed(deep, new P(24.3, ShipModel.DRAFT + 1.4, 34.2), Math.atan2(1.2 - 24.3, -11.9 - 34.2), 5);
        else if (haunt == 13) placed(deep, new P(13.3, ShipModel.DRAFT + 1.4, 25.5), Math.atan2(3.9 - 13.3, 8 - 25.5), 5);
        else placed(body, new P(60, 30, 0), 0.1, 1);
        own = 0;
        tex = ship;
    }

    /** 14: all of them high and dry; 15: in the pen. */
    private static void intruso() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/intruso.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        var body = new dev.brunodev.ships.IntrusoBody();
        if (haunt == 14) {
            own = 9;
            placed(body.pose(0, 0, false, 3), new P(58.9, 30, 0.6), 0.5, 1);
            placed(body.pose(0, 1, false, 3), new P(59.3, 30, -0.9), 0.3, 1);
            placed(body.pose(1, 0.8, false, 8), new P(60.2, 30, 0.1), 0.9, 1);
            placed(body.pose(2, 0, false, 5), new P(61.2, 30, 0.4), 0.1, 1);
            placed(body.pose(2, 0, true, 5), new P(61.1, 31.1, -0.4), 0.2, 1);
            own = 0;
        } else {
            placed(body.pose(0, 1, false, 3), new P(-3.6, ShipModel.DECK, 2.4), 0.6, 1);
            placed(body.pose(1, 0.8, false, 8), new P(-1.1, ShipModel.DECK, 2.6), 0.9, 1);
            placed(body.pose(2, 0, false, 5), new P(-2.9, ShipModel.DECK, 0.6), 0.6, 1);
        }
        tex = ship;
    }

    /** 49: three sizes of it, high and dry; 50: in the galley; 51: at an engine. */
    private static void fire() {
        var it = new dev.brunodev.ships.FogoBody();
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/fogo.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        own = 15;
        double[][] at = haunt == 49 ? new double[][] {{59.2, 30, 0, 0.3}, {60.2, 30, 0, 0.65}, {61.4, 30, 0, 1}}
            : haunt == 50 ? new double[][] {{-2.75, 6.06, -14.75, 1}, {-2.25, 6.06, -15.75, 0.9}, {-3.25, 6.06, -16.25, 0.7}, {-1.75, 6.06, -14.25, 0.5}, {-1.75, 6.06, -16.75, 1}} : new double[][] {{1.25, 1.06, -14.25, 1}, {0.75, 1.06, -15.25, 0.8}, {0.25, 1.06, -13.75, 0.6}, {1.25, 1.06, -16.25, 1}, {-0.75, 1.06, -14.75, 0.4}};
        int n = 0;
        for (double[] f : at) {
            ShipModel.Mesh one = it.pose((int) (f[0] * 7 + f[2] * 13), 31, f[3]);
            n = Math.max(n, one.quads.size());
            placed(one, new P(f[0], f[1], f[2]), 0, 1);
        }
        System.out.println("flame " + n);
        own = 0;
        tex = ship;
    }

    /** 44: the diver, high and dry; 45: with somebody's breath; 46: on the valve; 47: in the passage; 48: on deck, his hose behind him. */
    private static void diver(ShipModel m) {
        var it = new dev.brunodev.ships.MergulhadorBody();
        double[] at = haunt < 46 ? new double[] {60, 30, 0, 0} : haunt == 46 ? new double[] {-0.1, 1, -11.0, 100} : haunt == 47 ? new double[] {0, 6, -16.2, 0} : new double[] {-0.4, 6, 7.2, 35};
        double yaw = Math.toRadians(at[3]);
        P foot = new P(at[0], at[1], at[2]);
        if (haunt < 46) own = 9;
        double a = -Math.sin(yaw) * 0.42 + at[0], b = -Math.cos(yaw) * 0.42 + at[2];
        double[][] line = haunt == 46 ? new double[][] {{a, at[1] + 1.6, b}, {a - 0.3, at[1] + 0.6, b - 0.2}, {-0.3, at[1] + 0.05, -11.6}, {0.7, at[1] + 0.05, -11.5}, {1.2, at[1] + 0.5, -10.8}, {1.2, at[1] + 1.12, -10.42}}
            : new double[][] {{a, at[1] + 1.6, b}, {a - 0.1, at[1] + 0.7, b - 0.25}, {a - 0.3, at[1] + 0.05, b - 0.6}, {a - 1.6, at[1] + 0.05, b - 1.1}, {a - 2.4, at[1] + 0.08, b - 0.6}};
        BufferedImage ship = tex;
        BufferedImage mine;
        try {
            mine = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/mergulhador.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        if (haunt == 46 || haunt == 48) for (int i = 0; i + 1 < line.length; i++) {
            double x = line[i + 1][0] - line[i][0], y = line[i + 1][1] - line[i][1], z = line[i + 1][2] - line[i][2], far = Math.sqrt(x * x + y * y + z * z);
            var q = new org.joml.Quaterniond().rotationTo(0, -1, 0, x, y, z);
            for (int k = 0; k < (i + 2 == line.length ? 2 : 1); k++) {
                boolean end = k == 1;
                ShipModel.Mesh piece = new ShipModel.Mesh();
                piece.copy(end ? it.coupling() : m.hose, p -> {
                    var v = q.transform(new org.joml.Vector3d(p.x(), end ? p.y() - far : p.y() * far, p.z()));
                    return new P(v.x, v.y, v.z);
                }, new P(line[i][0], line[i][1], line[i][2]));
                tex = end ? mine : ship;
                placed(piece, new P(0, 0, 0), 0, 1);
            }
        }
        tex = mine;
        var look = new dev.brunodev.ships.MergulhadorBody.Look(23, haunt == 45 || haunt == 46 ? 0 : 1, haunt == 45 ? 1 : 0, haunt == 46 ? 1 : 0, 0.5);
        int n = 0;
        for (ShipModel.Mesh part : new ShipModel.Mesh[] {it.pose(look), it.glow(look)}) {
            n += part.quads.size();
            placed(part, foot, yaw, 1);
        }
        System.out.println("diver " + n);
        tex = ship;
        own = 0;
    }

    /** 41: the one who fishes from below, with his line; 42: the right way up, high and dry. */
    private static void fisher(ShipModel m) {
        var it = new dev.brunodev.ships.PescadorBody();
        double x = -6.04;
        P at = haunt == 42 ? new P(60, 30, 0) : new P(x - 2.7, ShipModel.DRAFT - 3.6, 5);
        if (haunt == 42) own = 9;
        else for (P[] l : haunt == 43 ? new P[][] {{new P(3.3, 6.08, 6.6), new P(6.14, 7.04, 6.8)}} : new P[][] {{new P(x + 2.4, 6.08, 5.2), new P(x, 6.03, 5)}, {new P(x, 6.03, 5), new P(at.x() + 2.3, at.y() - 1.55, at.z() - 0.2)}}) {
            P way = new P(l[1].x() - l[0].x(), l[1].y() - l[0].y(), l[1].z() - l[0].z());
            double far = Math.sqrt(way.x() * way.x() + way.y() * way.y() + way.z() * way.z());
            var q = new org.joml.Quaterniond().rotationTo(0, -1, 0, way.x(), way.y(), way.z());
            ShipModel.Mesh piece = new ShipModel.Mesh();
            piece.copy(m.thread, p -> {
                var v = q.transform(new org.joml.Vector3d(p.x(), p.y() * far, p.z()));
                return new P(v.x, v.y, v.z);
            }, l[0]);
            placed(piece, new P(0, 0, 0), 0, 1);
        }
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/pescador.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        int n = 0;
        for (ShipModel.Mesh part : new ShipModel.Mesh[] {it.pose(12, haunt == 42 ? 0 : 1), it.glow(12, haunt == 42 ? 0 : 1)}) {
            n += part.quads.size();
            ShipModel.Mesh turned = new ShipModel.Mesh();
            turned.copy(part, p -> haunt == 42 ? p : new P(p.x(), -p.y(), -p.z()), new P(0, 0, 0));
            placed(turned, at, 0, 1);
        }
        System.out.println("fisher " + n);
        tex = ship;
        own = 0;
    }

    /** 31 to 38: the door that is none, in each of its places; 39: open; 40: the same, high and dry. */
    private static void mimic(ShipModel m) {
        double[][] spots = {{-0.6, 6, -19.5, 90}, {0.6, 6, -14.4, -90}, {-0.6, 8.5, -18.6, 90}, {0.6, 8.5, -15.3, -90}, {2.6, 3.5, -10.12, 180}, {-3.6, 3.5, -9.88, 0}, {2.7, 1, -10.12, 180}, {3.6, 1, -9.88, 0}};
        double[] at = haunt < 39 ? spots[haunt - 31] : haunt == 39 ? spots[0] : new double[] {60, 30, 0, 0};
        double open = haunt < 39 ? 0.06 : 1.9, yaw = Math.toRadians(at[3]);
        int steel = at[1] < 6 ? 2 : 0;
        P foot = new P(at[0], at[1], at[2]);
        if (haunt == 40) own = 9;
        placed(m.mimicFrame, foot, yaw, 1);
        var body = new dev.brunodev.ships.ImitadorBody();
        for (int pass = 0; pass < 2; pass++) {
            BufferedImage ship = tex;
            if (pass == 1) try {
                tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/imitador.png"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            if (pass == 1) placed(body.gullet(5, haunt < 39 ? 0 : 1, 0), foot, yaw, 1);
            for (int i = 0; i < 2; i++) {
                int s = i == 0 ? 1 : -1;
                P hinge = new P(foot.x() + Math.cos(yaw) * s * 0.5, foot.y(), foot.z() - Math.sin(yaw) * s * 0.5);
                placed(pass == 0 ? m.mimic.get(i + steel) : body.jaw(s), hinge, yaw + s * open, 1);
                double grip = steel > 0 ? 0.5 : 0.36, a = yaw + s * open;
                if (pass == 0 && i == 1) placed(steel > 0 ? m.doorWheel : m.doorLever, new P(hinge.x() + Math.cos(a) * grip + Math.sin(a) * 0.09, foot.y() + 1.02, hinge.z() - Math.sin(a) * grip + Math.cos(a) * 0.09), a - Math.PI / 2, 1);
            }
            tex = ship;
        }
        own = 0;
        System.out.println("mimic " + (body.gullet(5, 1, 0).quads.size() + 2 * body.jaw(1).quads.size()));
    }

    /** The freight: lashed to port, loose to starboard. */
    private static void freight(ShipModel m) {
        placed(m.barrel, new P(5.05, ShipModel.DECK, 9.05), 0, 1);
        placed(m.barrelTies, new P(5.05, ShipModel.DECK, 9.05), 0, 1);
        placed(m.box, new P(4.8, ShipModel.DECK, 8), 0, 1.2);
        placed(m.boxTies, new P(4.8, ShipModel.DECK, 8), 0, 1.2);
        placed(m.box, new P(-4.1, ShipModel.DECK, 14.7), 0.15, 1.1);
        ShipModel.Mesh lying = new ShipModel.Mesh();
        java.util.function.UnaryOperator<P> over = p -> new P(0.475 - p.y(), p.x() + 0.36, p.z());
        for (ShipModel.Quad q : m.barrel.quads) {
            P n = q.normal();
            lying.quads.add(new ShipModel.Quad(over.apply(q.a()), over.apply(q.b()), over.apply(q.c()), over.apply(q.d()), q.uv(), new P(-n.y(), n.x(), n.z()), q.glows()));
        }
        placed(lying, new P(-2.6, ShipModel.DECK, 12.6), 0.5, 1);
        System.out.println("freight " + m.barrel.quads.size() + " " + m.box.quads.size() + " ties " + m.barrelTies.quads.size() + " " + m.boxTies.quads.size());
    }

    /** 19: high and dry; 20: on the deck, next to the pen. */
    private static void crabs() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/caranguejo.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        var body = new dev.brunodev.ships.CaranguejoBody();
        if (haunt == 19) {
            own = 9;
            placed(body.pose(3, 0, 0, false), new P(60, 30, 0), 0.3, 1);
            placed(body.pose(8, 0.2, 1, false), new P(61.2, 30, -0.1), -0.1, 1);
            own = 0;
        } else {
            placed(body.pose(3, 1, 0, false), new P(-0.9, ShipModel.DECK, 4.6), 2.2, 1);
            placed(body.pose(9, 0.2, 1, false), new P(0.1, ShipModel.DECK, 4), 0.5, 1);
            placed(body.pose(14, 1, 1, false), new P(-1, ShipModel.DECK, 2.2), 1.2, 1);
        }
        System.out.println("crab " + body.pose(3, 0, 0, false).quads.size());
        tex = ship;
    }

    /** The rocks of the fog, ahead of the bow. */
    private static void stones() {
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/pedra.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        double[][] at = {{7, 56, 11}, {-11, 66, 12}, {-24, 50, 13}, {22, 74, 14}};
        for (double[] s : at) placed(dev.brunodev.ships.PedraBody.mesh((int) s[2]), new P(s[0], ShipModel.DRAFT, s[1]), 0, 1);
        tex = ship;
    }

    /** As in Mist: how far one sees, and the color of it. */
    private static void mist(double near, double far, int color_) {
        for (int y = 0; y < H * S; y++) for (int x = 0; x < W * S; x++) {
            int i = y * W * S + x;
            double vx = (x + 0.5 - W * S / 2.0) / focal, vy = (H * S / 2.0 - y - 0.5) / focal, wy = vy * cp + sp, t = wy < 0 ? (ShipModel.DRAFT - ey) / wy : 1e9;
            double k = Math.clamp((Math.min(depth[i], t) * Math.sqrt(1 + vx * vx + vy * vy) - near) / (far - near), 0, 1);
            int c = 0;
            for (int s = 0; s <= 16; s += 8) c |= (int) ((color[i] >> s & 255) * (1 - k) + (color_ >> s & 255) * k) << s;
            color[i] = c;
        }
    }

    private static void haunt(ShipModel m) {
        if (haunt >= 49) {
            fire();
            return;
        }
        if (haunt >= 44) {
            diver(m);
            return;
        }
        if (haunt >= 41) {
            fisher(m);
            return;
        }
        if (haunt >= 31) {
            mimic(m);
            return;
        }
        if (haunt == 21) {
            freight(m);
            return;
        }
        if (haunt >= 19) {
            crabs();
            return;
        }
        if (haunt >= 16) {
            stones();
            return;
        }
        if (haunt >= 14) {
            intruso();
            return;
        }
        if (haunt >= 10) {
            olho();
            return;
        }
        if (haunt == 8) sharks();
        else if (haunt >= 3 && haunt < 9) leviathan();
        if (haunt == 0 || haunt >= 3 && haunt < 9) return;
        var body = new dev.brunodev.ships.CoisaBody();
        P at = haunt == 9 ? new P(60, 30, 0) : new P(0, haunt == 1 ? ShipModel.LOWER : ShipModel.TWEEN - 0.3, 6.6);
        ShipModel.Mesh it = body.pose(haunt == 2 ? new dev.brunodev.ships.CoisaBody.Look(9, 1, 0.15, 0, 0, 0, 1) : new dev.brunodev.ships.CoisaBody.Look(25, haunt == 9 ? 0.4 : 1, 1, 1, haunt == 9 ? 0.25 : 0.8, 0, 0)), turned = new ShipModel.Mesh();
        java.util.function.UnaryOperator<P> over = p -> haunt == 2 ? new P(-p.x(), -p.y(), p.z()) : p;
        turned.copy(it, over, new P(0, 0, 0));
        BufferedImage ship = tex;
        try {
            tex = ImageIO.read(new File("src/main/resources/assets/ships/textures/entity/coisa.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        if (haunt == 9) own = 9;
        placed(turned, at, 0, 1.15);
        if (haunt == 9) placed(body.pose(new dev.brunodev.ships.CoisaBody.Look(40, 1, 0.05, 0, 0, 0, 0)), new P(62.2, 30, 0), 0, 1.15);
        own = 0;
        tex = ship;
    }

    private static boolean idol;
    private static boolean caught;

    /** One of the anchors hangs from its chain. */
    private static boolean anchored;

    /** Height of the water in the lowest rooms. */
    private static double flooded;

    /** A mesh turned around the vertical. */
    private static ShipModel.Mesh sideways(ShipModel.Mesh mesh) {
        ShipModel.Mesh up = new ShipModel.Mesh();
        java.util.function.UnaryOperator<P> turn = p -> new P(-p.y(), p.x(), p.z());
        for (ShipModel.Quad q : mesh.quads) up.quads.add(new ShipModel.Quad(turn.apply(q.a()), turn.apply(q.b()), turn.apply(q.c()), turn.apply(q.d()), q.uv(), turn.apply(q.normal()), q.glows()));
        return up;
    }

    private static void placed(ShipModel.Mesh mesh, P at, double yaw, double wide) {
        ShipModel.Mesh turned = new ShipModel.Mesh();
        double c = Math.cos(yaw), s = Math.sin(yaw);
        for (ShipModel.Quad q : mesh.quads) {
            P[] p = {q.a(), q.b(), q.c(), q.d(), q.normal()};
            for (int i = 0; i < 5; i++) {
                double w = i < 4 ? wide : 1;
                p[i] = new P(p[i].x() * w * c + p[i].z() * s, p[i].y() * w, -p[i].x() * w * s + p[i].z() * c);
            }
            turned.quads.add(new ShipModel.Quad(p[0], p[1], p[2], p[3], q.uv(), p[4], q.glows()));
        }
        mesh(turned, at, 1);
    }

    /** 0: flat; 10 to 20: how rough, times ten; 30: rough with the big wave about to hit. */
    private static int sea;

    private static double seaTime() {
        return 4321;
    }

    /** The water as the shader moves it, seen from a ship that rides on it. */
    private static void sea(ShipModel m) {
        double rough = sea == 30 ? 0.3 : (sea - 10) / 10.0;
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        java.util.List<Double> lights = new java.util.ArrayList<>();
        int n = 110;
        P[][] p = new P[2 * n + 1][2 * n + 1];
        for (int i = 0; i <= 2 * n; i++) for (int j = 0; j <= 2 * n; j++) {
            double x = i - n, z = j - n;
            double[] d = dev.brunodev.ships.Waves.move(x, z, seaTime(), rough, 0);
            double h = d[1] - level(rough);
            if (sea == 30) h += dev.brunodev.ships.Waves.swell(x, z, Math.hypot(Math.max(Math.abs(x) - 6, 0), Math.max(Math.abs(z - 2) - 30, 0)),
                dev.brunodev.ships.Waves.crest(-14, 6), dev.brunodev.ships.Waves.swellHeight(-14, 0.5, 6));
            p[i][j] = new P(x + d[0], ShipModel.DRAFT + h, z + d[2]);
        }
        for (int i = 0; i < 2 * n; i++) for (int j = 0; j < 2 * n; j++) {
            if (ShipModel.inside(i - n + 0.5, ShipModel.DRAFT, j - n + 0.5)) continue;
            P a = p[i][j], b = p[i][j + 1], c = p[i + 1][j + 1], e = p[i + 1][j];
            double sx = (e.y() - a.y() + c.y() - b.y()) / 2, sz = (b.y() - a.y() + c.y() - e.y()) / 2, l = Math.sqrt(1 + sx * sx + sz * sz);
            double sun = (-sx * 0.487 + 0.812 - sz * 0.325) / l / 0.812;
            boolean foam = a.y() - ShipModel.DRAFT > (sea == 30 ? 4.4 : Math.max(0.5, rough * 1.5));
            int slot = (foam ? ShipModel.Mat.PILLOW : ShipModel.Mat.BLUE).slot();
            float u = (slot % 16 + 0.55f) / 16, w = (slot / 16 + 0.55f) / 16, t = 0.12f / 16;
            ShipModel.Quad q = new ShipModel.Quad(a, b, c, e, new float[] {u, w, u, w + t, u + t, w + t, u + t, w}, new P(0, 1, 0), false);
            double light = Math.clamp(1 + (sun - 1) * 1.6, 0.55, 1.5);
            P[] ps = {q.a(), q.b(), q.c(), q.d()};
            double[][] v = new double[4][];
            for (int k = 0; k < 4; k++) {
                double[] g = view(ps[k].x(), ps[k].y(), ps[k].z());
                v[k] = new double[] {g[0], g[1], g[2], q.uv()[k * 2], q.uv()[k * 2 + 1], 1};
            }
            clip(new double[][] {v[0], v[1], v[2]}, light);
            clip(new double[][] {v[0], v[2], v[3]}, light);
        }
        for (int i = 0; i < color.length; i++) if (depth[i] > 1e8) color[i] = 0x9CC3E6;
    }

    /** What the ship rose with the water; its tilt is left out of these pictures. */
    private static double level(double rough) {
        double sum = 0;
        for (int i = -2; i <= 2; i++) for (int j = -1; j <= 1; j++) sum += dev.brunodev.ships.Waves.height(j * 4, i * 12, seaTime(), rough, 0);
        return sum / 15;
    }

    private static double[] view(double x, double y, double z) {
        x -= ex; y -= ey; z -= ez;
        double rx = -(x * cy - z * sy), f = x * sy + z * cy;   // right-handed: looking at +z, +x is to the left
        return new double[] {rx, y * cp - f * sp, f * cp + y * sp};
    }

    private static boolean fallen;

    /** Someone thrown down by a wave, caught in the middle of the fall or after it. */
    private static ShipModel.Mesh crew(ShipModel m, int i) {
        double[][] feet = {{-2, 6, 0}, {-0.6, 6, -1}, {-2.6, 6, 2}, {0, 6, -15}, {0.1, 6, -16.6}};
        dev.brunodev.ships.Ragdoll body = new dev.brunodev.ships.Ragdoll(m.solids, feet[i], i * 100, new double[] {0.3, 0.25, 0.05 * i}, i);
        for (int t = 0; t < (i == 1 ? 6 : 40); t++) body.tick(m.solids, feet[i], 0, new double[] {-0.2, -0.98, 0});
        // Boxes of the player model, in pixels: from, to
        double[][] boxes = {{-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-1, -2, -2, 3, 10, 2}, {-3, -2, -2, 1, 10, 2}, {-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};
        ShipModel.Mat[] looks = {ShipModel.Mat.PILLOW, ShipModel.Mat.YELLOW, ShipModel.Mat.YELLOW, ShipModel.Mat.YELLOW, ShipModel.Mat.BLUE, ShipModel.Mat.BLUE};
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        dev.brunodev.ships.Ragdoll.Part[] parts = body.parts(1);
        for (int k = 0; k < parts.length; k++) {
            double[] b = boxes[k];
            P[] c = new P[8];
            for (int j = 0; j < 8; j++) {
                org.joml.Vector3f v = new org.joml.Vector3f((float) b[(j & 1) * 3], (float) b[(j >> 1 & 1) * 3 + 1], (float) b[(j >> 2 & 1) * 3 + 2]).mul((float) dev.brunodev.ships.Ragdoll.PX);
                parts[k].turn().transform(v).add(parts[k].pivot());
                c[j] = new P(v.x, v.y, v.z);
            }
            int slot = looks[k].slot();
            float u = (slot % 16 + 0.2f) / 16, w = (slot / 16 + 0.2f) / 16, e = 0.3f / 16;
            int[][] faces = {{0, 1, 3, 2}, {5, 4, 6, 7}, {4, 0, 2, 6}, {1, 5, 7, 3}, {4, 5, 1, 0}, {2, 3, 7, 6}};
            for (int[] f : faces) {
                P p = c[f[1]], q = c[f[0]], r = c[f[3]], s = c[f[2]];
                double ax = q.x() - p.x(), ay = q.y() - p.y(), az = q.z() - p.z(), bx = s.x() - p.x(), by = s.y() - p.y(), bz = s.z() - p.z();
                double nx = az * by - ay * bz, ny = ax * bz - az * bx, nz = ay * bx - ax * by, l = Math.sqrt(nx * nx + ny * ny + nz * nz);
                mesh.quads.add(new ShipModel.Quad(p, q, r, s, new float[] {u, w + e, u + e, w + e, u + e, w, u, w}, new P(nx / l, ny / l, nz / l), false));
            }
        }
        return mesh;
    }

    /** Night as Night.java makes it, with the lamps of the ship: burning, or without power. */
    private static boolean dark;
    private static double power;
    private static boolean torch;

    /** Light with that of a flashlight held beside the eye, as lamps.glsl has it. a: how far off the middle of the picture, in degrees. */
    private static double torchlight(double light, double a, double far) {
        if (!torch) return light;
        double t = Math.clamp((a - 4) / 17, 0, 1), core = 1 - t * t * (3 - 2 * t), h = Math.clamp((a - 14) / 32, 0, 1);
        double sum = (core * core + 0.1 * Math.exp(-Math.pow((a - 17) / 2.6, 2)) + 0.1 * (1 - h * h * (3 - 2 * h))) / (1 + far * far / 160) * 0.85;
        return light + Math.min(1, 1.5 * sum) * Math.max(0, 1 - light);
    }
    private static dev.brunodev.ships.Lamps lamps;
    private static ShipModel.Mesh below, hull;
    private static final java.util.Map<ShipModel.Mesh, float[]> lit = new java.util.IdentityHashMap<>(), beams = new java.util.IdentityHashMap<>();
    private static final double HAZE = 0.032;

    /** The game's lightmap at half moon, with the brightness setting in the middle. */
    private static double lightmap(double block, double sky) {
        double c = Math.min(1, 0.012 + 0.9 * 0.06 * curve(sky) + 1.4 * curve(block)), bright = 1 - Math.pow(1 - c, 4);
        return c + (bright - c) * 0.5 * 0.4;
    }

    private static double curve(double level) {
        return level / 15 / (4 - 3 * level / 15);
    }

    private static double shine(ShipModel.Mesh mesh, int corner, P at) {
        boolean inside = ShipModel.indoors(at.x(), at.y(), at.z());
        double block = lit.containsKey(mesh) ? Math.max(lit.get(mesh)[corner], beams.get(mesh)[corner]) : Math.max(lamps.at(at.x(), at.y() + 0.15, at.z()), lamps.beam(at.x(), at.y() + 0.15, at.z()));
        block = Math.max(block, own);
        boolean under = mesh == below || !lit.containsKey(mesh) && ShipModel.inside(at.x(), at.y(), at.z());
        return lightmap(Math.max(block * power, mesh != hull && (lit.containsKey(mesh) || inside) ? power > 0 ? 3 : 2 : 0), under ? 0 : 15);
    }

    private static void mesh(ShipModel.Mesh mesh, P at, double scale) {
        float[] open = shades.get(mesh);
        int number = -1;
        for (ShipModel.Quad q : mesh.quads) {
            number++;
            if (cut && (q.a().x() + q.c().x()) / 2 * scale + at.x() > 0.9) continue;
            P n = q.normal();
            double l0 = Math.max(0, (n.x() * 0.2 + n.y() - n.z() * 0.7) / 1.237), l1 = Math.max(0, (-n.x() * 0.2 + n.y() + n.z() * 0.7) / 1.237);
            double light = q.glows() ? 1.1 : Math.min(1, 0.4 + 0.6 * (l0 + l1)) * dim;
            P[] ps = {q.a(), q.b(), q.c(), q.d()};
            double[][] v = new double[4][];
            for (int i = 0; i < 4; i++) {
                double[] c = view(ps[i].x() * scale + at.x(), ps[i].y() * scale + at.y(), ps[i].z() * scale + at.z());
                v[i] = new double[] {c[0], c[1], c[2], q.uv()[i * 2], q.uv()[i * 2 + 1], (open == null ? 1 : open[number * 4 + i]) * (!dark || q.glows() && (power > 0 || !lit.containsKey(mesh)) ? 1 : shine(mesh, number * 4 + i, at))};
            }
            clip(new double[][] {v[0], v[1], v[2]}, light);
            clip(new double[][] {v[0], v[2], v[3]}, light);
        }
    }

    private static void clip(double[][] t, double light) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            double[] a = t[i], b = t[(i + 1) % 3];
            if (a[2] > 0.05) out.add(a);
            if (a[2] > 0.05 != b[2] > 0.05) {
                double k = (0.05 - a[2]) / (b[2] - a[2]);
                double[] c = new double[6];
                for (int j = 0; j < 6; j++) c[j] = a[j] + (b[j] - a[j]) * k;
                out.add(c);
            }
        }
        for (int i = 1; i + 1 < out.size(); i++) tri(out.get(0), out.get(i), out.get(i + 1), light);
    }

    private static void tri(double[] a, double[] b, double[] c, double light) {
        double cx = W * S / 2.0, cz = H * S / 2.0;
        double ax = cx + a[0] / a[2] * focal, ay = cz - a[1] / a[2] * focal, bx = cx + b[0] / b[2] * focal, by = cz - b[1] / b[2] * focal, dx = cx + c[0] / c[2] * focal, dy = cz - c[1] / c[2] * focal;
        double area = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax);
        if (area >= 0) return;   // back face, culled as in the game
        int x0 = (int) Math.max(0, Math.min(ax, Math.min(bx, dx))), x1 = (int) Math.min(W * S - 1, Math.max(ax, Math.max(bx, dx)) + 1);
        int y0 = (int) Math.max(0, Math.min(ay, Math.min(by, dy))), y1 = (int) Math.min(H * S - 1, Math.max(ay, Math.max(by, dy)) + 1);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            double px = x + 0.5, py = y + 0.5;
            double wb = ((px - ax) * (dy - ay) - (py - ay) * (dx - ax)) / area, wc = ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / area, wa = 1 - wb - wc;
            if (wa < 0 || wb < 0 || wc < 0) continue;
            double iz = wa / a[2] + wb / b[2] + wc / c[2], z = 1 / iz;
            int i = y * W * S + x;
            if (z >= depth[i]) continue;
            double u = (wa * a[3] / a[2] + wb * b[3] / b[2] + wc * c[3] / c[2]) * z, v = (wa * a[4] / a[2] + wb * b[4] / b[2] + wc * c[4] / c[2]) * z;
            int p = tex.getRGB(Math.clamp((int) (u * tex.getWidth()), 0, tex.getWidth() - 1), Math.clamp((int) (v * tex.getHeight()), 0, tex.getHeight() - 1));
            if (p >>> 24 < 128) continue;
            depth[i] = z;
            if (dark) haze(i, p, torchlight(light * (wa * a[5] / a[2] + wb * b[5] / b[2] + wc * c[5] / c[2]) * z, Math.toDegrees(Math.atan(Math.hypot(px - cx, py - cz) / focal)), z), Math.hypot(z, Math.hypot((px - cx) / focal * z, (py - cz) / focal * z)));
            else color[i] = scale(p, light * (wa * a[5] / a[2] + wb * b[5] / b[2] + wc * c[5] / c[2]) * z);
        }
    }

    private static int scale(int p, double f) {
        return (int) Math.min(255, (p >> 16 & 255) * f) << 16 | (int) Math.min(255, (p >> 8 & 255) * f) << 8 | (int) Math.min(255, (p & 255) * f);
    }

    private static void haze(int i, int p, double light, double far) {
        double fog = Math.clamp((far - 4) / 72, 0, 1);
        int c = scale(p, light * (1 - fog)), h = (int) (HAZE * 255 * fog);
        color[i] = Math.min(255, (c >> 16) + h) << 16 | Math.min(255, (c >> 8 & 255) + h) << 8 | Math.min(255, (c & 255) + h);
    }

    /** The black water, with what the shader of the terrain adds to it. */
    private static void nightSea(int i, double vx, double vy, double wy, double t) {
        double f = cp - vy * sp, x = ex - vx * t * cy + f * t * sy, z = ez + vx * t * sy + f * t * cy, far = Math.hypot(t, Math.hypot(vx * t, vy * t));
        P lamp = dev.brunodev.ships.Lamps.SEARCHLIGHTS.get(0), aim = dev.brunodev.ships.Lamps.AIM;
        double wx = x, wdy = ShipModel.DRAFT - lamp.y(), wz = z - lamp.z(), d = Math.sqrt(wx * wx + wdy * wdy + wz * wz), mid = Math.clamp(((wdy * aim.y() + wz * aim.z()) / d - 0.95) / 0.04, 0, 1);
        double beam = power * mid * mid * (3 - 2 * mid) * Math.exp(-d / 90), glow = power * 0.3 * Math.exp(-Math.hypot(Math.max(Math.abs(x) - 5, 0), Math.max(Math.abs(z - 2) - 22, 0)) / 4.5);
        double fog = Math.clamp((far - 4) / 72, 0, 1) * (1 - Math.min(beam * 1.3, 0.8)), light = torchlight(lightmap(0, 15) + beam + glow, Math.toDegrees(Math.atan(Math.hypot(vx, vy))), far) * (1 - fog);
        int c = scale(0x3B6CA0, light), h = (int) (HAZE * 255 * fog);
        color[i] = Math.min(255, (c >> 16) + h) << 16 | Math.min(255, (c >> 8 & 255) + h) << 8 | Math.min(255, (c & 255) + h);
    }

    /** Sky, and the sea as a see-through sheet at the waterline. */
    private static void water() {
        for (int y = 0; y < H * S; y++) for (int x = 0; x < W * S; x++) {
            int i = y * W * S + x;
            double vx = (x + 0.5 - W * S / 2.0) / focal, vy = (H * S / 2.0 - y - 0.5) / focal;
            double wy = vy * cp + sp;
            if (depth[i] > 1e8) color[i] = dark ? 0x070809 : 0x9CC3E6;
            double t = wy < 0 ? (ShipModel.DRAFT - ey) / wy : -1;
            if (t > 0 && t < depth[i] && !dry(vx, wy, vy, t)) {
                if (dark) {
                    nightSea(i, vx, vy, wy, t);
                    continue;
                }
                double k = depth[i] > 1e8 ? 0.9 : 0.62;
                int c = color[i];
                color[i] = (int) ((c >> 16 & 255) * (1 - k) + 0x2B * k) << 16 | (int) ((c >> 8 & 255) * (1 - k) + 0x5C * k) << 8 | (int) ((c & 255) * (1 - k) + 0x9A * k);
            }
        }
    }

    private static boolean dry(double vx, double wy, double vy, double t) {
        if (cut || ShipModel.inside(ex, ey, ez)) return true;
        double f = cp - vy * sp, x = ex - vx * t * cy + f * t * sy, z = ez + vx * t * sy + f * t * cy;
        return ShipModel.inside(x, ShipModel.DRAFT, z);
    }

    private static BufferedImage image() {
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int r = 0, g = 0, b = 0;
            for (int k = 0; k < S * S; k++) {
                int p = color[(y * S + k / S) * W * S + x * S + k % S];
                r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255;
            }
            out.setRGB(x, y, r / (S * S) << 16 | g / (S * S) << 8 | b / (S * S));
        }
        return out;
    }
}
