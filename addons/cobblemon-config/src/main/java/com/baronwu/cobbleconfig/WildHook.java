package com.baronwu.cobbleconfig;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 1.0.0 只对玩家附近已选中的野生候选做一次放行判定。没有规则时直接返回。
 * 事件中不读文件、不扫描群系、不加载区块。读取最终形态，以兼容群体生成。
 */
final class WildHook {
    static void subscribe() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(event -> {
            var rules = CobbleConfig.rules;
            if (rules.table().isEmpty() || event.isCanceled()
                    || !(event.getSpawner() instanceof PlayerSpawner)) return;
            var pokemon = event.getEntity().getPokemon();
            if (!pokemon.isWild()) return;
            String id = SpawnRules.species(pokemon.getSpecies().getResourceIdentifier().getPath());
            String variant = SpawnRules.form(id, pokemon.getForm().getAspects());
            double rate = rules.rate(event.getSpawnablePosition().getBiomeName().toString(), id, variant);
            if (rate <= 0 || (rate < 100 && ThreadLocalRandom.current().nextDouble(100) >= rate)) event.cancel();
        });
    }

    static Set<String> identifiers() {
        var result = new HashSet<String>();
        for (var species : PokemonSpecies.getImplemented()) {
            String id = SpawnRules.species(species.getResourceIdentifier().getPath());
            result.add(id);
            for (var form : species.getForms()) add(result, id, form.getAspects());
        }
        return Set.copyOf(result);
    }

    static void add(Set<String> ids, String id, Collection<String> aspects) {
        if (aspects.contains("zen-mode")) return;
        String suffix = SpawnRules.form(id, aspects);
        if (!suffix.equals("normal")) {
            ids.add(id + "@normal");
            ids.add(id + "@" + suffix);
        }
    }
}
