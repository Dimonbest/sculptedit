package dev.sculptedit.we;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.command.tool.brush.Brush;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import dev.sculptedit.geom.Shapes;
import dev.sculptedit.geom.Vec;

import java.util.Random;
import java.util.Set;

/** Кисти. Размер (size) - тот же, что меняется командой WorldEdit /size. */
final class Brushes {
    private Brushes() {
    }

    static void place(EditSession editSession, Set<Shapes.Pos> blocks, Pattern pattern) throws MaxChangedBlocksException {
        for (Shapes.Pos p : blocks) {
            editSession.setBlock(BlockVector3.at(p.x(), p.y(), p.z()), pattern);
        }
    }

    static Vec vec(BlockVector3 p) {
        return new Vec(p.x(), p.y(), p.z());
    }

    /** Шип растёт из блока, по которому кликнули, в сторону игрока. */
    static Brush spike(Player player, double length) {
        Random random = new Random();
        return (editSession, position, pattern, size) -> {
            Vector3 look = player.getLocation().getDirection();
            Vec jitter = new Vec(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).mul(0.12);
            Vec direction = new Vec(-look.x(), -look.y(), -look.z()).normalize().add(jitter);
            place(editSession, Shapes.spike(vec(position), direction, length, Math.min(size, 8)), pattern);
        };
    }

    static Brush boulder(double roughness) {
        Random random = new Random();
        return (editSession, position, pattern, size) ->
                place(editSession, Shapes.boulder(vec(position), Math.min(size, 32), roughness, random.nextLong()), pattern);
    }

    /** Свисающие пряди под нижними гранями блоков в радиусе кисти. */
    static Brush vine(double chance, int maxLength) {
        Random random = new Random();
        return (editSession, position, pattern, size) -> {
            int r = (int) Math.ceil(Math.min(size, 24));
            // Сначала собираем места крепления, чтобы новые пряди не становились опорой для следующих.
            java.util.List<BlockVector3> anchors = new java.util.ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dy * dy + dz * dz > r * r) {
                            continue;
                        }
                        BlockVector3 p = position.add(dx, dy, dz);
                        if (!isAir(editSession, p) && isAir(editSession, p.add(0, -1, 0)) && random.nextDouble() < chance) {
                            anchors.add(p);
                        }
                    }
                }
            }
            for (BlockVector3 anchor : anchors) {
                int length = 1 + random.nextInt(maxLength);
                for (int i = 1; i <= length; i++) {
                    BlockVector3 p = anchor.add(0, -i, 0);
                    if (!isAir(editSession, p)) {
                        break;
                    }
                    editSession.setBlock(p, pattern);
                }
            }
        };
    }

    private static boolean isAir(EditSession editSession, BlockVector3 p) {
        return editSession.getBlock(p).getBlockType().getMaterial().isAir();
    }
}
