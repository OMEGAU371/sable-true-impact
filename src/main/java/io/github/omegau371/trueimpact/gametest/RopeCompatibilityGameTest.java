package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.physics.object.rope.RopePhysicsObject;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class RopeCompatibilityGameTest {
    // Issues #9/#10: force the actual backend to load and create a rope under Mixin.
    @GameTest(batch = "ti_RopeCompatibilityGameTest", templateNamespace = "sable", template = "physicstest.gravity")
    public static void ropeLifecycle(GameTestHelper helper) {
        var pipeline = SubLevelPhysicsSystem.get(helper.getLevel()).getPipeline();
        var points = new ArrayList<>(List.of(new Vector3d(0, 90, 0),
            new Vector3d(0, 89, 0), new Vector3d(0, 88, 0)));
        var rope = pipeline.addRope(new RopePhysicsObject(points, 1.0));
        try {
            rope.wakeUp();
            rope.readPose(points);
            helper.assertTrue(!points.isEmpty() && points.stream().allMatch(Vector3d::isFinite),
                "Invalid rope pose");
        } finally {
            rope.remove();
        }
        helper.succeed();
    }
}
