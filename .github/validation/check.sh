cat >> build.gradle <<'GRADLE'

neoForge.runs.server {
    systemProperty 'neoforge.gameTestServer','true'
    jvmArgument '-Xmx2700m'
}
GRADLE
d=src/main/java/com/baronwu/fantasticworld
sed -i 's/"mixins": \[/"mixins": ["ProbeWorld", /' src/main/resources/bfw.client.mixins.json
cat > "$d/mixin/ProbeWorld.java" <<'JAVA'
package com.baronwu.fantasticworld.mixin;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameTestServer.class)
abstract class ProbeWorld {
    @Redirect(method="lambda$create$1",at=@At(value="FIELD",target="Lnet/minecraft/world/level/levelgen/presets/WorldPresets;FLAT:Lnet/minecraft/resources/ResourceKey;"))
    private static ResourceKey<WorldPreset> normal(){return WorldPresets.NORMAL;}
    @Redirect(method="lambda$create$1",at=@At(value="FIELD",target="Lnet/minecraft/gametest/framework/GameTestServer;WORLD_OPTIONS:Lnet/minecraft/world/level/levelgen/WorldOptions;"))
    private static WorldOptions options(){return new WorldOptions(new java.util.SplittableRandom(961226).nextLong(),false,false);}
}
JAVA
mkdir -p src/main/resources/data/barons_fantastic_world/structure
python3 - <<'PY'
import gzip,struct
def name(s):
 return struct.pack('>H',len(s))+s.encode()
def item(k,v):
 return b'\x03'+name(k)+struct.pack('>i',v)
def lst(k,t,l):
 return b'\x09'+name(k)+bytes([t])+struct.pack('>i',len(l))+b''.join(l)
data=b'\x0a\x00\x00'+item('DataVersion',3955)+lst('size',3,[struct.pack('>i',3)]*3)+lst('palette',10,[b'\x08'+name('Name')+name('minecraft:air')+b'\x00'])+lst('blocks',10,[])+lst('entities',10,[])+b'\x00'
with gzip.open('src/main/resources/data/barons_fantastic_world/structure/probe.nbt','wb') as f:f.write(data)
PY
cp .github/validation/Probe.java "$d/Probe.java"
bash gradlew --no-daemon --max-workers=3 -Dorg.gradle.jvmargs=-Xmx2g runServer
