package dev.sculptedit.we;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.math.BlockVector3;
import dev.sculptedit.geom.Noise;

import java.util.stream.Stream;

/**
 * Маски, доступные во всех командах WorldEdit:
 * #crack[6,0.1]     сеть трещин (размер ячейки, ширина)
 * #speckle[3,40]    пятна (размер, процент покрытия)
 * #open[2,50]       вокруг не меньше 50% воздуха в радиусе 2
 * #shadowed[8]      над блоком в пределах 8 блоков есть что-то непустое
 */
final class BlockMasks extends InputParser<Mask> {

    BlockMasks(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        return Stream.of("#crack[", "#speckle[", "#open[", "#shadowed[").filter(s -> s.startsWith(input));
    }

    @Override
    public Mask parseFromInput(String input, ParserContext context) throws InputParseException {
        Syntax syntax = Syntax.of(input);
        if (syntax == null) {
            return null;
        }
        String[] args = syntax.body().split(",", -1);
        long seed = System.nanoTime();
        switch (syntax.name()) {
            case "#crack" -> {
                double size = Math.max(2, arg(args, 0, 6));
                double width = arg(args, 1, 0.1);
                return p -> {
                    Noise.Cell c = Noise.cell(p.x() / size, p.y() / size, p.z() / size, seed);
                    return c.second() - c.first() < width;
                };
            }
            case "#speckle" -> {
                double size = Math.max(1, arg(args, 0, 3));
                double coverage = arg(args, 1, 40) / 100;
                return p -> Noise.value(p.x() / size, p.y() / size, p.z() / size, seed) < coverage;
            }
            case "#open" -> {
                int radius = (int) Math.max(1, Math.min(5, arg(args, 0, 2)));
                double need = arg(args, 1, 50) / 100;
                Extent extent = context.requireExtent();
                return p -> airShare(extent, p, radius) >= need;
            }
            case "#shadowed" -> {
                int height = (int) Math.max(1, Math.min(64, arg(args, 0, 8)));
                Extent extent = context.requireExtent();
                return p -> {
                    for (int dy = 1; dy <= height; dy++) {
                        if (!isAir(extent, p.add(0, dy, 0))) {
                            return true;
                        }
                    }
                    return false;
                };
            }
            default -> {
                return null;
            }
        }
    }

    private static double arg(String[] args, int index, double fallback) throws InputParseException {
        return index < args.length && !args[index].isEmpty() ? Syntax.number(args[index]) : fallback;
    }

    private static boolean isAir(Extent extent, BlockVector3 p) {
        return extent.getBlock(p).getBlockType().getMaterial().isAir();
    }

    private static double airShare(Extent extent, BlockVector3 p, int r) {
        int air = 0;
        int total = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    total++;
                    if (isAir(extent, p.add(dx, dy, dz))) {
                        air++;
                    }
                }
            }
        }
        return (double) air / total;
    }
}
