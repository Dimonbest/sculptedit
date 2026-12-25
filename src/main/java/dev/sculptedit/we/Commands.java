package dev.sculptedit.we;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.command.tool.BrushTool;
import com.sk89q.worldedit.command.tool.InvalidToolBindException;
import com.sk89q.worldedit.command.tool.brush.Brush;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.HandSide;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.World;
import dev.sculptedit.geom.Shapes;
import dev.sculptedit.geom.Trees;
import dev.sculptedit.geom.Vec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Разбор и выполнение команды /se. Работает только через API WorldEdit. */
public final class Commands {
    public static final List<String> SUBCOMMANDS = List.of("help", "point", "spline", "rope", "spikes", "tree", "brush");
    private static final String PERMISSION = "sculptedit.use";
    private static final double MAX_PATH = 1000;

    private record Points(World world, List<Vec> list) {
    }

    private final Map<UUID, Points> points = new HashMap<>();
    private static boolean parsersRegistered;

    /** Подключает паттерны и маски к WorldEdit (один раз за запуск игры). */
    public static synchronized void registerParsers() {
        if (parsersRegistered) {
            return;
        }
        WorldEdit worldEdit = WorldEdit.getInstance();
        worldEdit.getPatternFactory().register(new BlockPatterns(worldEdit));
        worldEdit.getMaskFactory().register(new BlockMasks(worldEdit));
        parsersRegistered = true;
    }

    public void run(Player player, String input) {
        if (!player.hasPermission(PERMISSION)) {
            fail(player, "Нет прав: нужен оператор или разрешение " + PERMISSION);
            return;
        }
        String[] args = input.trim().split("\\s+");
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(player);
        try {
            switch (args[0]) {
                case "point" -> point(player, args);
                case "spline" -> spline(player, session, args);
                case "rope" -> rope(player, session, args);
                case "spikes" -> spikes(player, session, args);
                case "tree" -> tree(player, session, args);
                case "brush" -> brush(player, session, args);
                default -> help(player);
            }
        } catch (WorldEditException e) {
            // Сюда попадают ошибки паттернов и превышение лимита блоков.
            fail(player, e.getMessage());
        } catch (IllegalArgumentException e) {
            fail(player, e.getMessage());
        }
    }

    private void help(Player player) {
        for (String line : new String[] {
                "/se point add|undo|clear|list - точки по блоку, на который смотрите",
                "/se spline <паттерн> [радиус] [радиус_в_конце]",
                "/se rope <паттерн> [провис] [радиус]",
                "/se spikes <паттерн> <кол-во> <длина> [радиус] [подъём 0..1]",
                "/se tree oak|cherry|willow|spruce [высота 10..40] [наклон -30..30] - дерево на блоке, на который смотрите",
                "/se brush spike <паттерн> [длина] [радиус]",
                "/se brush boulder <паттерн> [радиус] [шероховатость 0..1]",
                "/se brush vine <паттерн> [радиус] [шанс %] [длина]",
                "/se brush tree oak|cherry|willow|spruce [высота] [наклон]",
                "/se brush off",
                "Паттерны: #vgrad[..] #patches[..] #cells[..]",
                "Маски: #crack[..] #speckle[..] #open[..] #shadowed[..]"}) {
            info(player, line);
        }
    }

    private void point(Player player, String[] args) {
        String action = args.length > 1 ? args[1] : "add";
        Points current = points.get(player.getUniqueId());
        if (current == null || !current.world().equals(player.getWorld())) {
            current = new Points(player.getWorld(), new ArrayList<>());
            points.put(player.getUniqueId(), current);
        }
        List<Vec> list = current.list();
        switch (action) {
            case "add" -> {
                list.add(Brushes.vec(target(player)));
                info(player, "Точка " + list.size() + " добавлена");
            }
            case "undo" -> {
                if (!list.isEmpty()) {
                    list.remove(list.size() - 1);
                }
                info(player, "Осталось точек: " + list.size());
            }
            case "clear" -> {
                list.clear();
                info(player, "Точки очищены");
            }
            case "list" -> {
                info(player, "Точек: " + list.size());
                for (Vec v : list) {
                    info(player, (int) v.x() + " " + (int) v.y() + " " + (int) v.z());
                }
            }
            default -> fail(player, "Используйте: /se point add|undo|clear|list");
        }
    }

    private void spline(Player player, LocalSession session, String[] args) throws WorldEditException {
        Pattern pattern = pattern(player, session, args, 1);
        double start = number(args, 2, 0, 0, 16);
        double end = number(args, 3, start, 0, 16);
        List<Vec> path = Shapes.spline(path(player));
        checkLength(path);
        apply(player, session, Shapes.tube(path, start, end), pattern);
    }

    private void rope(Player player, LocalSession session, String[] args) throws WorldEditException {
        Pattern pattern = pattern(player, session, args, 1);
        double sag = number(args, 2, 3, -64, 64);
        double radius = number(args, 3, 0, 0, 8);
        List<Vec> list = path(player);
        checkLength(list);
        Set<Shapes.Pos> blocks = new java.util.LinkedHashSet<>();
        for (int i = 1; i < list.size(); i++) {
            blocks.addAll(Shapes.tube(Shapes.rope(list.get(i - 1), list.get(i), sag), radius, radius));
        }
        apply(player, session, blocks, pattern);
    }

    private void spikes(Player player, LocalSession session, String[] args) throws WorldEditException {
        Pattern pattern = pattern(player, session, args, 1);
        int count = (int) number(args, 2, 12, 1, 200);
        double length = number(args, 3, 10, 1, 100);
        double radius = number(args, 4, 1, 0, 6);
        double lift = number(args, 5, 0.3, 0, 1);
        Vec center = Brushes.vec(target(player));
        apply(player, session, Shapes.burst(center, count, length, radius, lift, new Random()), pattern);
    }

    private void tree(Player player, LocalSession session, String[] args) throws WorldEditException {
        TreeSettings settings = treeSettings(player, session, args, 1);
        BlockVector3 ground = target(player);
        try (EditSession editSession = session.createEditSession(player)) {
            try {
                plant(editSession, player, ground, settings);
            } finally {
                session.remember(editSession);
            }
            editSession.flushSession();
            info(player, "Дерево выросло, блоков: " + editSession.getBlockChangeCount());
        }
    }

    private record TreeSettings(String style, int height, double lean, Pattern trunk, Pattern branches, Pattern leaves) {
    }

    /** Читает "вид [высота] [наклон]", начиная с args[index]. */
    private static TreeSettings treeSettings(Player player, LocalSession session, String[] args, int index)
            throws InputParseException {
        String style = args.length > index ? args[index] : "oak";
        if (!Trees.STYLES.contains(style)) {
            throw new IllegalArgumentException("Деревья: oak, cherry, willow, spruce");
        }
        int height = (int) number(args, index + 1, 20, 10, 40);
        double lean = number(args, index + 2, 0, -30, 30);
        // Материалы: низ ствола и корни, ветки, листья.
        String[] blocks = switch (style) {
            case "cherry" -> new String[] {"cherry_wood", "cherry_wood", "cherry_leaves[persistent=true]"};
            case "willow" -> new String[] {"oak_wood", "oak_wood",
                    "80%oak_leaves[persistent=true],20%azalea_leaves[persistent=true]"};
            case "spruce" -> new String[] {"spruce_wood", "spruce_wood", "spruce_leaves[persistent=true]"};
            default -> new String[] {"70%stripped_spruce_wood,30%spruce_planks", "dark_oak_wood",
                    "oak_leaves[persistent=true]"};
        };
        return new TreeSettings(style, height, lean, pattern(player, session, blocks, 0),
                pattern(player, session, blocks, 1), pattern(player, session, blocks, 2));
    }

    /** Сажает дерево на блок ground; наклон - в сторону игрока. */
    private static void plant(EditSession editSession, Player player, BlockVector3 ground, TreeSettings settings)
            throws MaxChangedBlocksException {
        BlockVector3 base = ground.add(0, 1, 0);
        Vec toPlayer = new Vec(player.getLocation().toVector().x() - (base.x() + 0.5), 0,
                player.getLocation().toVector().z() - (base.z() + 0.5));
        Trees.Tree tree = Trees.lean(Trees.grow(settings.style(), settings.height(), new Random().nextLong()),
                toPlayer, settings.lean(), settings.height());
        for (Shapes.Pos p : tree.trunk()) {
            editSession.setBlock(base.add(p.x(), p.y(), p.z()), settings.trunk());
        }
        for (Shapes.Pos p : tree.branches()) {
            editSession.setBlock(base.add(p.x(), p.y(), p.z()), settings.branches());
        }
        // Листья ставим только в пустые места, чтобы не портить постройки и землю.
        for (Shapes.Pos p : tree.leaves()) {
            BlockVector3 at = base.add(p.x(), p.y(), p.z());
            if (editSession.getBlock(at).getBlockType().getMaterial().isAir()) {
                editSession.setBlock(at, settings.leaves());
            }
        }
    }

    private void brush(Player player, LocalSession session, String[] args) throws WorldEditException {
        String type = args.length > 1 ? args[1] : "";
        var item = player.getItemInHand(HandSide.MAIN_HAND).getType();
        if (type.equals("off")) {
            try {
                session.setTool(item, null);
            } catch (InvalidToolBindException e) {
                throw new IllegalArgumentException("Этот предмет не может быть инструментом");
            }
            info(player, "Кисть убрана с предмета в руке");
            return;
        }
        if (type.equals("tree")) {
            TreeSettings settings = treeSettings(player, session, args, 2);
            try {
                session.forceBrush(item, (editSession, position, material, radius) ->
                        plant(editSession, player, position, settings), PERMISSION);
            } catch (InvalidToolBindException e) {
                throw new IllegalArgumentException("Возьмите в руку предмет, а не блок (например, палку)");
            }
            info(player, "Кисть tree привязана. Правый клик по земле - посадить дерево");
            return;
        }
        Brush brush;
        double size;
        switch (type) {
            case "spike" -> {
                double length = number(args, 3, 12, 1, 100);
                size = number(args, 4, 2, 0, 8);
                brush = Brushes.spike(player, length);
            }
            case "boulder" -> {
                size = number(args, 3, 4, 1, 32);
                brush = Brushes.boulder(number(args, 4, 0.4, 0, 1));
            }
            case "vine" -> {
                size = number(args, 3, 5, 1, 24);
                double chance = number(args, 4, 25, 1, 100) / 100;
                brush = Brushes.vine(chance, (int) number(args, 5, 6, 1, 64));
            }
            default -> throw new IllegalArgumentException("Кисти: spike, boulder, vine, tree, off");
        }
        Pattern pattern = pattern(player, session, args, 2);
        try {
            BrushTool tool = session.forceBrush(item, brush, PERMISSION);
            tool.setFill(pattern);
            tool.setSize(size);
        } catch (InvalidToolBindException e) {
            throw new IllegalArgumentException("Возьмите в руку предмет, а не блок (например, палку)");
        }
        info(player, "Кисть " + type + " привязана. Правый клик - применить");
    }

    private static void apply(Player player, LocalSession session, Set<Shapes.Pos> blocks, Pattern pattern)
            throws WorldEditException {
        try (EditSession editSession = session.createEditSession(player)) {
            try {
                Brushes.place(editSession, blocks, pattern);
            } finally {
                // Даже при превышении лимита уже поставленное можно отменить через //undo.
                session.remember(editSession);
            }
            editSession.flushSession();
            info(player, "Изменено блоков: " + editSession.getBlockChangeCount());
        }
    }

    private static Pattern pattern(Player player, LocalSession session, String[] args, int index)
            throws InputParseException {
        if (index >= args.length) {
            throw new IllegalArgumentException("Не указан паттерн. Подробнее: /se help");
        }
        ParserContext context = new ParserContext();
        context.setActor(player);
        context.setWorld(player.getWorld());
        context.setExtent(player.getWorld());
        context.setSession(session);
        return WorldEdit.getInstance().getPatternFactory().parseFromInput(args[index], context);
    }

    private List<Vec> path(Player player) {
        Points current = points.get(player.getUniqueId());
        if (current == null || !current.world().equals(player.getWorld()) || current.list().size() < 2) {
            throw new IllegalArgumentException("Нужно минимум 2 точки: /se point add");
        }
        return current.list();
    }

    private static void checkLength(List<Vec> path) {
        if (Shapes.length(path) > MAX_PATH) {
            throw new IllegalArgumentException("Путь длиннее " + (int) MAX_PATH + " блоков");
        }
    }

    private static BlockVector3 target(Player player) {
        Location location = player.getBlockTrace(200);
        if (location == null) {
            throw new IllegalArgumentException("Посмотрите на блок (не дальше 200 блоков)");
        }
        return location.toVector().toBlockPoint();
    }

    private static double number(String[] args, int index, double fallback, double min, double max) {
        if (index >= args.length) {
            return fallback;
        }
        double value;
        try {
            value = Double.parseDouble(args[index]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Это не число: " + args[index]);
        }
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException("Число " + args[index] + " вне диапазона " + min + ".." + max);
        }
        return value;
    }

    private static void info(Player player, String message) {
        player.printInfo(TextComponent.of(message));
    }

    private static void fail(Player player, String message) {
        player.printError(TextComponent.of(message == null ? "Ошибка" : message));
    }
}
