package com.vitalink.createsoulsmechanisms.client.model;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import com.vitalink.createsoulsmechanisms.client.model.generated.GeneratedModels;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.vertex.MutableVertexList;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.QuadMesh;
import dev.engine_room.flywheel.lib.model.SimpleModel;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Uses the exact same build-generated vertices as the ModelPart fallback. */
public final class CSMFlywheelModels {
    private static final Map<String, Model> CACHE = new ConcurrentHashMap<>();
    public static Model get(String part) {
        return CACHE.computeIfAbsent(part, id -> {
            var meshes = new ArrayList<Model.ConfiguredMesh>();
            for (var layer : GeneratedModels.layers(id)) {
                var material = SimpleMaterial.builder().texture(layer.texture()).blur(false).mipmap(false)
                    .backfaceCulling(false).cutout(CutoutShaders.ONE_TENTH).build();
                meshes.add(new Model.ConfiguredMesh(material, new GeneratedMesh(layer.quads())));
            }
            return new SimpleModel(meshes);
        });
    }
    private static final class GeneratedMesh implements QuadMesh {
        private final float[][] quads;
        private final Vector4f sphere;
        GeneratedMesh(float[][] quads) {
            this.quads = quads;
            float radiusSquared = 0;
            for (float[] q : quads) for (int i = 3; i < q.length; i += 5)
                radiusSquared = Math.max(radiusSquared, q[i]*q[i] + q[i+1]*q[i+1] + q[i+2]*q[i+2]);
            sphere = new Vector4f(0, 0, 0, (float)Math.sqrt(radiusSquared));
        }
        @Override public int vertexCount() { return quads.length * 4; }
        @Override public Vector4fc boundingSphere() { return sphere; }
        @Override public void write(MutableVertexList vertices) {
            int index = 0;
            for (float[] q : quads) for (int i = 3; i < q.length; i += 5) {
                vertices.x(index,q[i]); vertices.y(index,q[i+1]); vertices.z(index,q[i+2]);
                vertices.u(index,q[i+3]); vertices.v(index,q[i+4]);
                vertices.r(index,1); vertices.g(index,1); vertices.b(index,1); vertices.a(index,1);
                vertices.overlay(index,OverlayTexture.NO_OVERLAY); vertices.light(index,0);
                vertices.normalX(index,q[0]); vertices.normalY(index,q[1]); vertices.normalZ(index,q[2]);
                index++;
            }
        }
    }
}
