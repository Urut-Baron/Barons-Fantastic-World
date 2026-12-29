package com.baronwu.cobbleconfig;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.*;
import com.cobblemon.mod.common.api.spawning.detail.*;
import com.cobblemon.mod.common.api.spawning.position.*;
import com.cobblemon.mod.common.api.spawning.spawner.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 1.0.0 隔离世界中把真实实体交给方块宝可梦事件链，校验地区形态、群系覆盖和非自然生成。
 * 仅在 -PdeskServerQA 编译。测试修改一次性世界中指定区块的群系。
 */
@GameTestHolder("cobbleconfig")
@PrefixGameTestTemplate(false)
public final class SpawnCheck {
    @GameTest(template = "probe", timeoutTicks = 1200)
    public static void verify(GameTestHelper helper) {
        var world = helper.getLevel();
        var pool = CobblemonSpawnPools.INSTANCE.getWORLD_SPAWN_POOL();
        var registry = world.registryAccess().registryOrThrow(Registries.BIOME);
        var player = FakePlayerFactory.getMinecraft(world);
        var spawner = new PlayerSpawner(player, pool);
        var cause = new SpawnCause(spawner, player);
        var special = new SpawnCause(new BasicSpawner("non-natural", pool, 1.0f, Map.of("common", 1.0f)), player);
        var p = new BlockPos(8, 160, 8);
        var chunk = world.getChunkAt(p);
        for (String biome : List.of("snowy_slopes", "plains")) {
            var key = ResourceKey.create(Registries.BIOME, ResourceLocation.withDefaultNamespace(biome));
            var holder = registry.getHolderOrThrow(key);
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> holder, world.getChunkSource().randomState().sampler());
            var block = Blocks.GRASS_BLOCK.defaultBlockState();
            world.setBlock(p, block, 2);
            var zone = spawner.getGenerator().generate(spawner, new SpawningZoneInput(cause, world,
                    p.getX() - 6, p.getY() - 3, p.getZ() - 6, 13, 15, 13));
            for (var source : List.of(cause, special)) {
                var pos = new GroundedSpawnablePosition(source, world, p, 15, 15, true, List.of(), 10, List.of(block), zone);
                for (String spec : List.of("vulpix", "vulpix alolan", "eevee")) {
                    var entity = PokemonProperties.Companion.parse(spec).createEntity(world);
                    var event = new SpawnEvent<>(entity, pos);
                    CobblemonEvents.ENTITY_SPAWN.post(event);
                    boolean deny = source == cause && spec.startsWith("vulpix")
                            && !(biome.equals("snowy_slopes") && spec.endsWith("alolan"));
                    helper.assertTrue(event.isCanceled() == deny, "mismatch " + spec + " " + biome + " " + source);
                    entity.discard();
                }
            }
        }
        System.out.println("DESK_SERVER PASS 12 controlled events");
        helper.succeed();
    }
}
