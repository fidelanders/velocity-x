package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.gl.GlbModelLoader
import com.example.engine.gl.Mesh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlbModelLoaderTest {

    @Test
    fun parsesBundledLamborghiniGlbWithCorrectOrientationAndWheels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bytes = context.assets.open(GlbModelLoader.PLAYER_CAR_ASSET).use { it.readBytes() }
        val parsed = GlbModelLoader.parseGlb(bytes)
        assertNotNull("Expected 2021_lamborghini.glb to parse cleanly", parsed)

        val byName = parsed!!.nodes.associateBy { it.name }
        val expectedNodes = listOf(
            "body", "chassis_trim", "taillights", "headlights",
            "wheel_fl_tire", "wheel_fl_rim",
            "wheel_fr_tire", "wheel_fr_rim",
            "wheel_rl_tire", "wheel_rl_rim",
            "wheel_rr_tire", "wheel_rr_rim",
        )
        for (name in expectedNodes) {
            val node = byName[name]
            assertNotNull("Missing node: $name", node)
            assertTrue("Node $name should have vertices", node!!.vertices.isNotEmpty())
            assertTrue("Node $name should have indices", node.indices.isNotEmpty())
            assertEquals("Node $name indices must be triangle list", 0, node.indices.size % 3)
        }

        fun boundsZ(nodeName: String): Pair<Float, Float> {
            val v = byName[nodeName]!!.vertices
            var minZ = Float.POSITIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY
            var i = 0
            while (i < v.size) {
                val z = v[i + 2]
                if (z < minZ) minZ = z
                if (z > maxZ) maxZ = z
                i += Mesh.FLOATS_PER_VERTEX
            }
            return minZ to maxZ
        }

        // Body matches existing ~4.62m player car length, centered on Z=0
        val (bodyMinZ, bodyMaxZ) = boundsZ("body")
        assertEquals(4.62f, bodyMaxZ - bodyMinZ, 0.15f)
        assertEquals(0f, 0.5f * (bodyMinZ + bodyMaxZ), 0.15f)

        // Taillights face +Z (chase camera), headlights face -Z (road ahead)
        val (tlMinZ, tlMaxZ) = boundsZ("taillights")
        assertTrue("Taillights should face +Z camera (was $tlMinZ..$tlMaxZ)", 0.5f * (tlMinZ + tlMaxZ) > 1.8f)
        val (hlMinZ, hlMaxZ) = boundsZ("headlights")
        assertTrue("Headlights should face -Z ahead (was $hlMinZ..$hlMaxZ)", 0.5f * (hlMinZ + hlMaxZ) < -1.5f)

        // Front & rear wheels are symmetric across X=0
        val fl = byName["wheel_fl_tire"]!!.translation
        val fr = byName["wheel_fr_tire"]!!.translation
        assertEquals(0f, fl[0] + fr[0], 0.02f)
        assertTrue("Front wheels should be ahead (Z < 0)", fl[2] < -0.9f && fr[2] < -0.9f)
        val rl = byName["wheel_rl_tire"]!!.translation
        val rr = byName["wheel_rr_tire"]!!.translation
        assertEquals(0f, rl[0] + rr[0], 0.02f)
        assertTrue("Rear wheels should be behind (Z > 0)", rl[2] > 0.9f && rr[2] > 0.9f)
    }

    @Test
    fun parsesBundledPolyRaceTrackAndBuildsClosedLoopDefinition() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bytes = context.assets.open(GlbModelLoader.TRACK_ASSET).use { it.readBytes() }
        val parsed = GlbModelLoader.parseGlb(bytes)
        assertNotNull("Expected poly_race_track.glb to parse cleanly", parsed)
        assertTrue("Track should have merged chunks", parsed!!.nodes.isNotEmpty())
        for (node in parsed.nodes) {
            assertTrue("Chunk ${node.name} must have vertices", node.vertices.isNotEmpty())
            assertEquals("Chunk ${node.name} indices must be triangle list", 0, node.indices.size % 3)
        }

        val centerline = GlbModelLoader.parseTrackCenterline(bytes)
        assertNotNull("Expected embedded centerline in poly_race_track.glb", centerline)
        val (pts, halfWidth) = centerline!!
        assertTrue("Centerline should contain full loop waypoints", pts.size >= 40)
        assertTrue("Road half width should fit Lamborghini + passing traffic", halfWidth >= 7.5f)
        val maxY = pts.maxOf { it[1] }
        assertTrue("Track should include elevated hill/overpass bridge (maxY=$maxY)", maxY > 4.0f)

        val prev = com.example.engine.TrackDefinition.customPolyCenterline
        com.example.engine.TrackDefinition.customPolyCenterline = centerline
        try {
            val track = com.example.engine.TrackDefinition.forLocation(com.example.engine.CircuitLocation.POLY_CIRCUIT, seed = 42L)
            assertTrue("2-lap circuit should exceed 1200m (was ${track.finishDistance})", track.finishDistance > 1200f)
            assertTrue("First sample should start on main straight heading north (-Z)", track.samples[0].tangentZ < -0.9f)
        } finally {
            com.example.engine.TrackDefinition.customPolyCenterline = prev
        }
    }

    @Test
    fun parsesBundledTrafficPackWithTenOrientedVehicles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bytes = context.assets.open(GlbModelLoader.TRAFFIC_PACK_ASSET).use { it.readBytes() }
        val metas = GlbModelLoader.parseTrafficPackMeta(bytes)
        assertNotNull("Expected metadata for passenger car pack", metas)
        assertEquals("Expected all 10 passenger car variants", 10, metas!!.size)

        val parsed = GlbModelLoader.parseGlb(bytes)
        assertNotNull("Expected generic_passenger_car_pack.glb to parse cleanly", parsed)
        val byName = parsed!!.nodes.associateBy { it.name }

        for (meta in metas) {
            val body = byName[meta.bodyNode]
            val wheel = byName[meta.wheelNode]
            assertNotNull("Missing body mesh for ${meta.name}", body)
            assertNotNull("Missing wheel mesh for ${meta.name}", wheel)
            assertEquals("Expected 4 wheels on ${meta.name}", 4, meta.wheels.size)
            assertEquals("Indices must be triangle list on ${meta.name}", 0, body!!.indices.size % 3)

            // Wheels should sit flush on Y = 0
            val minWheelBottom = meta.wheels.minOf { it.y - meta.wheelRadius }
            assertEquals("Wheels should touch ground for ${meta.name}", 0f, minWheelBottom, 0.05f)

            // Taillights should face +Z (toward chase camera)
            if (meta.lightsNode.isNotEmpty()) {
                val lights = byName[meta.lightsNode]
                assertNotNull("Missing lights mesh for ${meta.name}", lights)
                val v = lights!!.vertices
                var sumZ = 0f
                var count = 0
                var i = 0
                while (i < v.size) {
                    sumZ += v[i + 2]
                    count++
                    i += Mesh.FLOATS_PER_VERTEX
                }
                val avgZ = sumZ / count.coerceAtLeast(1)
                assertTrue("Taillights should face +Z on ${meta.name} (avgZ=$avgZ)", avgZ > 1.0f)
            }
        }
    }
}
