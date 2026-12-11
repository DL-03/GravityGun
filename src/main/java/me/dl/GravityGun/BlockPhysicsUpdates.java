package me.dl.GravityGun;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

final class BlockPhysicsUpdates {
    // Reapplying an unchanged BlockState may be ignored; Paper exposes no Bukkit-level neighbor notification API.
    private static final ClassValue<Accessors> ACCESSORS = new ClassValue<>() {
        @Override
        protected Accessors computeValue(Class<?> blockClass) {
            try {
                Method getPosition = blockClass.getMethod("getPosition");
                Method getWorld = blockClass.getMethod("getWorld");
                return new Accessors(getPosition, getWorld);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(
                        "Paper does not expose the expected block neighbor update methods", exception);
            }
        }
    };

    private BlockPhysicsUpdates() {
    }

    static void updateNeighbors(JavaPlugin plugin, Collection<Block> blocks) {
        List<Block> uniqueBlocks = List.copyOf(new LinkedHashSet<>(blocks));
        Bukkit.getScheduler().runTask(plugin, () -> notifyNeighbors(uniqueBlocks));
    }

    private static void notifyNeighbors(Collection<Block> blocks) {
        for (Block block : blocks) {
            Accessors accessors = ACCESSORS.get(block.getClass());
            try {
                Object position = accessors.getPosition.invoke(block);
                Object world = accessors.getWorld.invoke(block);
                Object level = world.getClass().getMethod("getHandle").invoke(world);
                Object state = findOneArgumentMethod(level.getClass(), "getBlockState", position.getClass())
                        .invoke(level, position);
                Object sourceBlock = state.getClass().getMethod("getBlock").invoke(state);
                int updateFlags = 3;
                int updateLimit = 512;
                findUpdateMethod(level.getClass(), "updateNeighborsAt", position.getClass(), sourceBlock.getClass())
                        .invoke(level, position, sourceBlock);
                findUpdateMethod(level.getClass(), "updateNeighbourForOutputSignal",
                        position.getClass(), sourceBlock.getClass()).invoke(level, position, sourceBlock);
                findShapeUpdateMethod(state.getClass(), "updateNeighbourShapes", level.getClass(), position.getClass())
                        .invoke(state, level, position, updateFlags, updateLimit);
                findShapeUpdateMethod(state.getClass(), "updateIndirectNeighbourShapes",
                        level.getClass(), position.getClass()).invoke(state, level, position, updateFlags, updateLimit);
            } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
                throw new IllegalStateException(
                        "Unable to update neighboring blocks at " + block.getLocation(), exception);
            }
        }
    }

    private static Method findOneArgumentMethod(Class<?> type, String name, Class<?> argumentType)
            throws NoSuchMethodException {
        for (Method method : type.getMethods()) {
            Class<?>[] parameterTypes = method.getParameterTypes();
            if (method.getName().equals(name)
                    && parameterTypes.length == 1
                    && parameterTypes[0].isAssignableFrom(argumentType)) {
                return method;
            }
        }
        throw new NoSuchMethodException(name + "(BlockPos)");
    }

    private static Method findShapeUpdateMethod(Class<?> stateType, String name,
                                                Class<?> levelType, Class<?> positionType)
            throws NoSuchMethodException {
        for (Method method : stateType.getMethods()) {
            Class<?>[] parameterTypes = method.getParameterTypes();
            if (method.getName().equals(name)
                    && parameterTypes.length == 4
                    && parameterTypes[0].isAssignableFrom(levelType)
                    && parameterTypes[1].isAssignableFrom(positionType)
                    && parameterTypes[2] == int.class
                    && parameterTypes[3] == int.class) {
                return method;
            }
        }
        throw new NoSuchMethodException(name + "(LevelAccessor, BlockPos, int, int)");
    }

    private static Method findUpdateMethod(Class<?> levelType, String name,
                                           Class<?> positionType, Class<?> blockType)
            throws NoSuchMethodException {
        for (Method method : levelType.getMethods()) {
            Class<?>[] parameterTypes = method.getParameterTypes();
            if (method.getName().equals(name)
                    && parameterTypes.length == 2
                    && parameterTypes[0].isAssignableFrom(positionType)
                    && parameterTypes[1].isAssignableFrom(blockType)) {
                return method;
            }
        }
        throw new NoSuchMethodException(name + "(BlockPos, Block)");
    }

    private record Accessors(Method getPosition, Method getWorld) {
    }
}
