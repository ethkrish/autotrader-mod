package com.example.autotrader;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Minimal flood-fill walker: good enough for "walk across a small, known
 * room to a saved spot," not a general-purpose navigator. If your villager
 * or chest sit behind doors/fences you'll want to save a path of
 * waypoints instead of a single destination.
 */
public final class Pathfinder {
    private Pathfinder() {}

    private static final Direction[] H = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    public static boolean passable(Level level, BlockPos pos) {
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        return !dangerous(feet) && !dangerous(head)
                && feet.getCollisionShape(level, pos).isEmpty()
                && head.getCollisionShape(level, pos.above()).isEmpty();
    }

    public static boolean solidFloor(Level level, BlockPos pos) {
        return !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
    }

    private static boolean dangerous(BlockState state) {
        return state.liquid() || state.is(net.minecraft.tags.BlockTags.FIRE);
    }

    /** BFS over a small bounding box around start/goal; returns null if no path found. */
    public static java.util.List<BlockPos> find(Level level, BlockPos start, BlockPos goal, int maxNodes) {
        record Node(BlockPos pos, Node parent) {}
        ArrayDeque<Node> frontier = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        frontier.add(new Node(start, null));
        seen.add(start);
        int visited = 0;

        while (!frontier.isEmpty() && visited++ < maxNodes) {
            Node cur = frontier.poll();
            if (cur.pos.equals(goal)) {
                java.util.List<BlockPos> path = new java.util.ArrayList<>();
                for (Node n = cur; n != null; n = n.parent) path.add(0, n.pos);
                return path;
            }
            for (Direction d : H) {
                BlockPos next = cur.pos.relative(d);
                if (seen.contains(next)) continue;
                if (!passable(level, next) || !solidFloor(level, next)) continue;
                seen.add(next);
                frontier.add(new Node(next, cur));
            }
        }
        return null;
    }
}
