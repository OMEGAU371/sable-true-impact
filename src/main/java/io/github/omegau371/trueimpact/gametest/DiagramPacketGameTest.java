package io.github.omegau371.trueimpact.gametest;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.network.DiagramRequest;
import io.github.omegau371.trueimpact.network.DiagramSnapshot;
import io.github.omegau371.trueimpact.stress.SupportStress;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class DiagramPacketGameTest {
    @GameTest(batch = "ti_diagram", templateNamespace = "sable", template = "physicstest.gravity")
    public static void boundedStaticReadings(GameTestHelper helper) {
        var level = helper.getLevel();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        var body = new UUID(8, -3);
        try {
            var pull = new DiagramRequest(1024, body, -1, level.dimension().location());
            DiagramRequest.CODEC.encode(buf, pull);
            helper.assertTrue(DiagramRequest.CODEC.decode(buf).equals(pull) && !buf.isReadable(), "Lost diagram identity");
            var unloaded = new DiagramSnapshot(1024, body, -1, 10, 0, "moving", 0, 0, 0,
                    0, null, -1, false, false, List.of());
            DiagramSnapshot.CODEC.encode(buf, unloaded);
            var read = DiagramSnapshot.CODEC.decode(buf);
            helper.assertTrue(read.equals(unloaded) && !read.valid() && !buf.isReadable(),
                    "Missing sample was displayed as a safe load");
            buf.clear();
            var faces = new ArrayList<DiagramSnapshot.Face>();
            var materials = MaterialClass.values();
            var modes = SupportStress.Mode.values();
            for (int i = 0; i < SupportStress.MAX_CELLS * 3; i++) {
                int cell = i / 3;
                var low = new BlockPos(cell % 16 - 8, cell / 256 - 8, cell / 16 % 16 - 8);
                faces.add(new DiagramSnapshot.Face(low, i % 3, materials[i % materials.length],
                        materials[i / 7 % materials.length], modes[i % 4], i == 0 ? 0 : Math.nextUp(1.0),
                        Math.nextUp(2.0), i == 0 ? Double.POSITIVE_INFINITY : 2, i / 4 % 4,
                        Blocks.STRIPPED_SPRUCE_LOG, Blocks.COPPER_BLOCK));
            }
            var max = new DiagramSnapshot(1024, body, 1, 12345, Long.MIN_VALUE, "overload",
                    SupportStress.MAX_CELLS, 1, 0, Math.nextUp(1.0), faces.getLast().high(),
                    faces.size() - 1, true, true, faces);
            DiagramSnapshot.CODEC.encode(buf, max);
            helper.assertTrue(buf.readableBytes() < 529 * 1024, "Exceeded diagram wire bound");
            helper.assertTrue(DiagramSnapshot.CODEC.decode(buf).equals(max) && !buf.isReadable(),
                    "Mixed joints, critical index or strict overload threshold changed on the wire");
            buf.clear();
            DiagramSnapshot.CODEC.encode(buf, unloaded);
            buf.writerIndex(buf.writerIndex() - 1);
            buf.writeVarInt(Integer.MAX_VALUE);
            try {
                DiagramSnapshot.CODEC.decode(buf);
                helper.fail("Accepted an oversize face list");
            } catch (IllegalArgumentException expected) {
                helper.assertTrue(!buf.isReadable(), "Size check must precede allocation");
            }
            helper.succeed();
        } finally {
            buf.release();
        }
    }
}
