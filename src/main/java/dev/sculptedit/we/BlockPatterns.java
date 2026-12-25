package dev.sculptedit.we;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.block.BaseBlock;
import dev.sculptedit.geom.Noise;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Паттерны, доступные во всех командах WorldEdit:
 * #vgrad[a,b,c]        градиент по высоте выделения
 * #vgrad[60..90|a,b]   градиент по заданным высотам
 * #patches[6|a,b,c]    плавные пятна размером около 6 блоков
 * #cells[5|a,b,c]      ячейки (каждая из одного материала)
 */
final class BlockPatterns extends InputParser<Pattern> {

    private interface Picker {
        double pick(BlockVector3 p);
    }

    BlockPatterns(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        return Stream.of("#vgrad[", "#patches[", "#cells[").filter(s -> s.startsWith(input));
    }

    @Override
    public Pattern parseFromInput(String input, ParserContext context) throws InputParseException {
        Syntax syntax = Syntax.of(input);
        if (syntax == null) {
            return null;
        }
        return switch (syntax.name()) {
            case "#vgrad" -> gradient(syntax.body(), context);
            case "#patches" -> noise(syntax.body(), context, false);
            case "#cells" -> noise(syntax.body(), context, true);
            default -> null;
        };
    }

    private Pattern gradient(String body, ParserContext context) throws InputParseException {
        int bar = body.indexOf('|');
        int min;
        int max;
        if (bar >= 0) {
            String[] range = body.substring(0, bar).split("\\.\\.", -1);
            if (range.length != 2) {
                throw Syntax.error("Диапазон высот пишется так: #vgrad[60..90|stone,andesite]");
            }
            min = (int) Syntax.number(range[0]);
            max = (int) Syntax.number(range[1]);
        } else {
            try {
                Region region = context.requireSession().getSelection(context.requireWorld());
                min = region.getMinimumPoint().y();
                max = region.getMaximumPoint().y();
            } catch (IncompleteRegionException e) {
                throw Syntax.error("#vgrad: сделайте выделение или укажите высоты: #vgrad[60..90|...]");
            }
        }
        int low = Math.min(min, max);
        double span = Math.abs(max - min) + 1;
        // Небольшой случайный сдвиг смешивает соседние полосы, чтобы не было резких границ.
        return pattern(body.substring(bar + 1), context,
                p -> (p.y() - low + (Noise.hash(p.x(), p.y(), p.z(), 7) - 0.5) * 2) / span);
    }

    private Pattern noise(String body, ParserContext context, boolean cells) throws InputParseException {
        int bar = body.indexOf('|');
        double size = bar >= 0 ? Math.max(1, Syntax.number(body.substring(0, bar))) : 6;
        long seed = worldEdit.hashCode() ^ System.nanoTime();
        Picker picker = cells
                ? p -> Noise.cell(p.x() / size, p.y() / size, p.z() / size, seed).id()
                // Растягиваем середину диапазона, чтобы крайние материалы тоже встречались.
                : p -> (Noise.value(p.x() / size, p.y() / size, p.z() / size, seed) - 0.5) * 1.6 + 0.5;
        return pattern(body.substring(bar + 1), context, picker);
    }

    private Pattern pattern(String list, ParserContext context, Picker picker) throws InputParseException {
        List<Pattern> materials = new ArrayList<>();
        for (String token : Syntax.split(list)) {
            materials.add(worldEdit.getPatternFactory().parseFromInput(token, context));
        }
        return new Pattern() {
            @Override
            public BaseBlock applyBlock(BlockVector3 position) {
                int i = (int) Math.floor(picker.pick(position) * materials.size());
                i = Math.max(0, Math.min(materials.size() - 1, i));
                return materials.get(i).applyBlock(position);
            }
        };
    }
}
