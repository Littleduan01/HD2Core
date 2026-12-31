package com.myhd2.hd2core.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * Shared procedural 3D mesh and debug wireframe emitters for all MyHD2 GLSL VFX renderers.
 *
 * <p>All hot-path mesh builders use pure primitive double/float arithmetic
 * with ZERO per-vertex/per-quad {@link Vec3} allocations, eliminating millions of short-lived
 * heap objects per second during orbital barrages, acid streams, ricochets, and penetrations.
 */
@OnlyIn(Dist.CLIENT)
public final class HD2VfxMesh {

    private HD2VfxMesh() {
    }

    public static Vec3 safeNormalize(Vec3 v, Vec3 fallback) {
        if (v == null || v.lengthSqr() < 1.0E-8D) return fallback;
        return v.normalize();
    }

    /** Returns an orthonormal tangent vector perpendicular to unit vector {@code axis}. */
    public static Vec3 tangentOf(Vec3 axis) {
        double ax = axis.x, ay = axis.y, az = axis.z;
        double rx, ry, rz;
        if (Math.abs(ay) < 0.90D) {
            rx = -az; ry = 0.0D; rz = ax;
        } else {
            rx = 0.0D; ry = az; rz = -ay;
        }
        double inv = 1.0D / Math.max(1.0E-8D, Math.sqrt(rx * rx + ry * ry + rz * rz));
        return new Vec3(rx * inv, ry * inv, rz * inv);
    }

    public static void emitTri(BufferBuilder buf,
                               float x0, float y0, float z0, float u0, float v0,
                               float x1, float y1, float z1, float u1, float v1,
                               float x2, float y2, float z2, float u2, float v2,
                               float r, float g, float b, float a) {
        buf.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r, g, b, a);
        buf.addVertex(x1, y1, z1).setUv(u1, v1).setColor(r, g, b, a);
        buf.addVertex(x2, y2, z2).setUv(u2, v2).setColor(r, g, b, a);
    }

    public static void emitQuadRaw(BufferBuilder buf,
                                   float x0, float y0, float z0, float u0, float v0,
                                   float x1, float y1, float z1, float u1, float v1,
                                   float x2, float y2, float z2, float u2, float v2,
                                   float x3, float y3, float z3, float u3, float v3,
                                   float r, float g, float b, float a) {
        buf.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r, g, b, a);
        buf.addVertex(x1, y1, z1).setUv(u1, v1).setColor(r, g, b, a);
        buf.addVertex(x2, y2, z2).setUv(u2, v2).setColor(r, g, b, a);
        buf.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r, g, b, a);
        buf.addVertex(x2, y2, z2).setUv(u2, v2).setColor(r, g, b, a);
        buf.addVertex(x3, y3, z3).setUv(u3, v3).setColor(r, g, b, a);
    }

    public static void emitQuad(BufferBuilder buf,
                                Vec3 p0, float u0, float v0,
                                Vec3 p1, float u1, float v1,
                                Vec3 p2, float u2, float v2,
                                Vec3 p3, float u3, float v3,
                                float r, float g, float b, float a) {
        emitQuadRaw(buf,
                (float) p0.x, (float) p0.y, (float) p0.z, u0, v0,
                (float) p1.x, (float) p1.y, (float) p1.z, u1, v1,
                (float) p2.x, (float) p2.y, (float) p2.z, u2, v2,
                (float) p3.x, (float) p3.y, (float) p3.z, u3, v3,
                r, g, b, a);
    }

    public static void emitBillboard(BufferBuilder buf, Vec3 center, Vec3 camRight, Vec3 camUp,
                                     float halfSize, float r, float g, float b, float a) {
        emitBillboard(buf, center.x, center.y, center.z,
                camRight.x, camRight.y, camRight.z,
                camUp.x, camUp.y, camUp.z, halfSize, r, g, b, a);
    }

    public static void emitBillboard(BufferBuilder buf,
                                     double cx, double cy, double cz,
                                     double rx, double ry, double rz,
                                     double ux, double uy, double uz,
                                     float halfSize, float r, float g, float b, float a) {
        double hx = rx * halfSize, hy = ry * halfSize, hz = rz * halfSize;
        double vx = ux * halfSize, vy = uy * halfSize, vz = uz * halfSize;
        emitQuadRaw(buf,
                (float) (cx - hx - vx), (float) (cy - hy - vy), (float) (cz - hz - vz), 0.0F, 0.0F,
                (float) (cx + hx - vx), (float) (cy + hy - vy), (float) (cz + hz - vz), 1.0F, 0.0F,
                (float) (cx + hx + vx), (float) (cy + hy + vy), (float) (cz + hz + vz), 1.0F, 1.0F,
                (float) (cx - hx + vx), (float) (cy - hy + vy), (float) (cz - hz + vz), 0.0F, 1.0F,
                r, g, b, a);
    }

    /** Surface-normal-aligned square quad (UV in [0,1]x[0,1]) for puddles, ground rings, scorch discs. */
    public static void emitOrientedDisc(BufferBuilder buf, Vec3 center, Vec3 normal,
                                        float halfRadius, float r, float g, float b, float a) {
        double nx = normal == null ? 0.0D : normal.x;
        double ny = normal == null ? 1.0D : normal.y;
        double nz = normal == null ? 0.0D : normal.z;
        double nLenSq = nx * nx + ny * ny + nz * nz;
        if (nLenSq < 1.0E-8D) { nx = 0.0D; ny = 1.0D; nz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(nLenSq); nx *= inv; ny *= inv; nz *= inv; }

        double t1x, t1y, t1z;
        if (Math.abs(ny) < 0.90D) { t1x = -nz; t1y = 0.0D; t1z = nx; }
        else { t1x = 0.0D; t1y = nz; t1z = -ny; }
        double inv1 = halfRadius / Math.max(1.0E-8D, Math.sqrt(t1x * t1x + t1y * t1y + t1z * t1z));
        t1x *= inv1; t1y *= inv1; t1z *= inv1;

        double t2x = ny * t1z - nz * t1y;
        double t2y = nz * t1x - nx * t1z;
        double t2z = nx * t1y - ny * t1x;
        double inv2 = halfRadius / Math.max(1.0E-8D, Math.sqrt(t2x * t2x + t2y * t2y + t2z * t2z));
        t2x *= inv2; t2y *= inv2; t2z *= inv2;

        double cx = center.x, cy = center.y, cz = center.z;
        emitQuadRaw(buf,
                (float) (cx - t1x - t2x), (float) (cy - t1y - t2y), (float) (cz - t1z - t2z), 0.0F, 0.0F,
                (float) (cx + t1x - t2x), (float) (cy + t1y - t2y), (float) (cz + t1z - t2z), 1.0F, 0.0F,
                (float) (cx + t1x + t2x), (float) (cy + t1y + t2y), (float) (cz + t1z + t2z), 1.0F, 1.0F,
                (float) (cx - t1x + t2x), (float) (cy - t1y + t2y), (float) (cz - t1z + t2z), 0.0F, 1.0F,
                r, g, b, a);
    }

    /**
     * Subdivided 3D sphere or dome shell oriented around {@code poleAxis} (zero Vec3 allocations).
     */
    public static void emitSphereShell(BufferBuilder buf, Vec3 center, Vec3 poleAxis,
                                       float radiusXZ, float radiusY,
                                       int slices, int stacks, float minLatFrac,
                                       float seedPhase, float wobbleAmp,
                                       float r, float g, float b, float a) {
        double ux = poleAxis == null ? 0.0D : poleAxis.x;
        double uy = poleAxis == null ? 1.0D : poleAxis.y;
        double uz = poleAxis == null ? 0.0D : poleAxis.z;
        double uLenSq = ux * ux + uy * uy + uz * uz;
        if (uLenSq < 1.0E-8D) { ux = 0.0D; uy = 1.0D; uz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(uLenSq); ux *= inv; uy *= inv; uz *= inv; }

        double t1x, t1y, t1z;
        if (Math.abs(uy) < 0.90D) { t1x = -uz; t1y = 0.0D; t1z = ux; }
        else { t1x = 0.0D; t1y = uz; t1z = -uy; }
        double inv1 = 1.0D / Math.max(1.0E-8D, Math.sqrt(t1x * t1x + t1y * t1y + t1z * t1z));
        t1x *= inv1; t1y *= inv1; t1z *= inv1;

        double t2x = uy * t1z - uz * t1y;
        double t2y = uz * t1x - ux * t1z;
        double t2z = ux * t1y - uy * t1x;

        double cx = center.x, cy = center.y, cz = center.z;
        double latStart = -Math.PI * 0.5D + minLatFrac * Math.PI;
        double latSpan = Math.PI * 0.5D - latStart;
        boolean hasWobble = wobbleAmp > 1e-4F;

        for (int st = 0; st < stacks; st++) {
            float v0 = st / (float) stacks;
            float v1 = (st + 1) / (float) stacks;
            double phi0 = latStart + latSpan * v0;
            double phi1 = latStart + latSpan * v1;
            double sinP0 = Math.sin(phi0), cosP0 = Math.cos(phi0);
            double sinP1 = Math.sin(phi1), cosP1 = Math.cos(phi1);

            for (int sl = 0; sl < slices; sl++) {
                float u0 = sl / (float) slices;
                float u1 = (sl + 1) / (float) slices;
                double th0 = u0 * Math.PI * 2.0D;
                double th1 = u1 * Math.PI * 2.0D;
                double c0 = Math.cos(th0), s0 = Math.sin(th0);
                double c1 = Math.cos(th1), s1 = Math.sin(th1);

                double d0x = t1x * c0 + t2x * s0, d0y = t1y * c0 + t2y * s0, d0z = t1z * c0 + t2z * s0;
                double d1x = t1x * c1 + t2x * s1, d1y = t1y * c1 + t2y * s1, d1z = t1z * c1 + t2z * s1;

                double sc00 = hasWobble ? wobbleScale(th0, sinP0, cosP0, seedPhase, wobbleAmp) : 1.0D;
                double sc10 = hasWobble ? wobbleScale(th1, sinP0, cosP0, seedPhase, wobbleAmp) : 1.0D;
                double sc11 = hasWobble ? wobbleScale(th1, sinP1, cosP1, seedPhase, wobbleAmp) : 1.0D;
                double sc01 = hasWobble ? wobbleScale(th0, sinP1, cosP1, seedPhase, wobbleAmp) : 1.0D;

                double rx00 = radiusXZ * sc00 * cosP0, ry00 = radiusY * sc00 * sinP0;
                double rx10 = radiusXZ * sc10 * cosP0, ry10 = radiusY * sc10 * sinP0;
                double rx11 = radiusXZ * sc11 * cosP1, ry11 = radiusY * sc11 * sinP1;
                double rx01 = radiusXZ * sc01 * cosP1, ry01 = radiusY * sc01 * sinP1;

                emitQuadRaw(buf,
                        (float) (cx + d0x * rx00 + ux * ry00), (float) (cy + d0y * rx00 + uy * ry00), (float) (cz + d0z * rx00 + uz * ry00), u0, v0,
                        (float) (cx + d1x * rx10 + ux * ry10), (float) (cy + d1y * rx10 + uy * ry10), (float) (cz + d1z * rx10 + uz * ry10), u1, v0,
                        (float) (cx + d1x * rx11 + ux * ry11), (float) (cy + d1y * rx11 + uy * ry11), (float) (cz + d1z * rx11 + uz * ry11), u1, v1,
                        (float) (cx + d0x * rx01 + ux * ry01), (float) (cy + d0y * rx01 + uy * ry01), (float) (cz + d0z * rx01 + uz * ry01), u0, v1,
                        r, g, b, a);
            }
        }
    }

    private static double wobbleScale(double theta, double sinP, double cosP, float phase, float wobble) {
        return 1.0D + wobble * (0.62D * Math.sin(theta * 3.0D + phase + sinP * 4.5D)
                + 0.38D * Math.cos(theta * 5.0D - phase * 1.4D + cosP * 5.2D));
    }

    /** Tapered open-ended 3D cone / frustum mesh along {@code axis} (zero Vec3 allocations). */
    public static void emitTaperedCone(BufferBuilder buf, Vec3 origin, Vec3 axis,
                                       float startRadius, float endRadius, float length,
                                       int sides, int rings,
                                       float r, float g, float b, float a) {
        double dx = axis == null ? 0.0D : axis.x;
        double dy = axis == null ? 1.0D : axis.y;
        double dz = axis == null ? 0.0D : axis.z;
        double dLenSq = dx * dx + dy * dy + dz * dz;
        if (dLenSq < 1.0E-8D) { dx = 0.0D; dy = 1.0D; dz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(dLenSq); dx *= inv; dy *= inv; dz *= inv; }

        double t1x, t1y, t1z;
        if (Math.abs(dy) < 0.90D) { t1x = -dz; t1y = 0.0D; t1z = dx; }
        else { t1x = 0.0D; t1y = dz; t1z = -dy; }
        double inv1 = 1.0D / Math.max(1.0E-8D, Math.sqrt(t1x * t1x + t1y * t1y + t1z * t1z));
        t1x *= inv1; t1y *= inv1; t1z *= inv1;

        double t2x = dy * t1z - dz * t1y;
        double t2y = dz * t1x - dx * t1z;
        double t2z = dx * t1y - dy * t1x;

        double ox = origin.x, oy = origin.y, oz = origin.z;
        for (int k = 0; k < rings; k++) {
            float v0 = k / (float) rings;
            float v1 = (k + 1) / (float) rings;
            double r0 = startRadius + (endRadius - startRadius) * v0;
            double r1 = startRadius + (endRadius - startRadius) * v1;
            double c0x = ox + dx * (length * v0), c0y = oy + dy * (length * v0), c0z = oz + dz * (length * v0);
            double c1x = ox + dx * (length * v1), c1y = oy + dy * (length * v1), c1z = oz + dz * (length * v1);

            for (int s = 0; s < sides; s++) {
                float u0 = s / (float) sides;
                float u1 = (s + 1) / (float) sides;
                double a0 = u0 * Math.PI * 2.0D, a1 = u1 * Math.PI * 2.0D;
                double ca0 = Math.cos(a0), sa0 = Math.sin(a0);
                double ca1 = Math.cos(a1), sa1 = Math.sin(a1);
                double n0x = t1x * ca0 + t2x * sa0, n0y = t1y * ca0 + t2y * sa0, n0z = t1z * ca0 + t2z * sa0;
                double n1x = t1x * ca1 + t2x * sa1, n1y = t1y * ca1 + t2y * sa1, n1z = t1z * ca1 + t2z * sa1;
                emitQuadRaw(buf,
                        (float) (c0x + n0x * r0), (float) (c0y + n0y * r0), (float) (c0z + n0z * r0), u0, v0,
                        (float) (c0x + n1x * r0), (float) (c0y + n1y * r0), (float) (c0z + n1z * r0), u1, v0,
                        (float) (c1x + n1x * r1), (float) (c1y + n1y * r1), (float) (c1z + n1z * r1), u1, v1,
                        (float) (c1x + n0x * r1), (float) (c1y + n0y * r1), (float) (c1z + n0z * r1), u0, v1,
                        r, g, b, a);
            }
        }
    }

    /** Velocity-aligned 3D stretched spindle (zero Vec3 allocations). */
    public static void emitSpindle(BufferBuilder buf, Vec3 center, Vec3 dir,
                                   float radius, float halfLen,
                                   float r, float g, float b, float a) {
        emitSpindle(buf, center.x, center.y, center.z, dir.x, dir.y, dir.z, radius, halfLen, r, g, b, a);
    }

    public static void emitSpindle(BufferBuilder buf,
                                   double cx, double cy, double cz,
                                   double vx, double vy, double vz,
                                   float radius, float halfLen,
                                   float r, float g, float b, float a) {
        double dLenSq = vx * vx + vy * vy + vz * vz;
        double dx, dy, dz;
        if (dLenSq < 1.0E-8D) { dx = 0.0D; dy = -1.0D; dz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(dLenSq); dx = vx * inv; dy = vy * inv; dz = vz * inv; }

        double ux, uy, uz;
        if (Math.abs(dy) < 0.90D) { ux = -dz; uy = 0.0D; uz = dx; }
        else { ux = 0.0D; uy = dz; uz = -dy; }
        double invU = radius / Math.max(1.0E-8D, Math.sqrt(ux * ux + uy * uy + uz * uz));
        ux *= invU; uy *= invU; uz *= invU;

        double wx = dy * uz - dz * uy;
        double wy = dz * ux - dx * uz;
        double wz = dx * uy - dy * ux;
        double invW = radius / Math.max(1.0E-8D, Math.sqrt(wx * wx + wy * wy + wz * wz));
        wx *= invW; wy *= invW; wz *= invW;

        float fx = (float) (cx + dx * halfLen);
        float fy = (float) (cy + dy * halfLen);
        float fz = (float) (cz + dz * halfLen);
        double backLen = halfLen * 1.35D;
        float bx = (float) (cx - dx * backLen);
        float by = (float) (cy - dy * backLen);
        float bz = (float) (cz - dz * backLen);

        float r0x = (float) (cx + ux), r0y = (float) (cy + uy), r0z = (float) (cz + uz);
        float r1x = (float) (cx + wx), r1y = (float) (cy + wy), r1z = (float) (cz + wz);
        float r2x = (float) (cx - ux), r2y = (float) (cy - uy), r2z = (float) (cz - uz);
        float r3x = (float) (cx - wx), r3y = (float) (cy - wy), r3z = (float) (cz - wz);
        float tailA = a * 0.65F;

        emitSpindleFace(buf, fx, fy, fz, bx, by, bz, r0x, r0y, r0z, r1x, r1y, r1z, 0.00F, 0.25F, r, g, b, a, tailA);
        emitSpindleFace(buf, fx, fy, fz, bx, by, bz, r1x, r1y, r1z, r2x, r2y, r2z, 0.25F, 0.50F, r, g, b, a, tailA);
        emitSpindleFace(buf, fx, fy, fz, bx, by, bz, r2x, r2y, r2z, r3x, r3y, r3z, 0.50F, 0.75F, r, g, b, a, tailA);
        emitSpindleFace(buf, fx, fy, fz, bx, by, bz, r3x, r3y, r3z, r0x, r0y, r0z, 0.75F, 1.00F, r, g, b, a, tailA);
    }

    private static void emitSpindleFace(BufferBuilder buf,
                                        float fx, float fy, float fz,
                                        float bx, float by, float bz,
                                        float p0x, float p0y, float p0z,
                                        float p1x, float p1y, float p1z,
                                        float u0, float u1,
                                        float r, float g, float b, float a, float tailA) {
        emitTri(buf, fx, fy, fz, u0, 0.0F, p0x, p0y, p0z, u0, 0.35F, p1x, p1y, p1z, u1, 0.35F, r, g, b, a);
        emitTri(buf, bx, by, bz, u1, 1.0F, p1x, p1y, p1z, u1, 0.35F, p0x, p0y, p0z, u0, 0.35F, r, g, b, tailA);
    }

    /** Expanding hollow 3D torus/ring skirt oriented around {@code normal} (zero Vec3 allocations). */
    public static void emitRingBand(BufferBuilder buf, Vec3 center, Vec3 normal,
                                    float innerR, float outerR, float innerLift, float outerLift,
                                    int segments, float r, float g, float b, float a) {
        double nx = normal == null ? 0.0D : normal.x;
        double ny = normal == null ? 1.0D : normal.y;
        double nz = normal == null ? 0.0D : normal.z;
        double nLenSq = nx * nx + ny * ny + nz * nz;
        if (nLenSq < 1.0E-8D) { nx = 0.0D; ny = 1.0D; nz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(nLenSq); nx *= inv; ny *= inv; nz *= inv; }

        double t1x, t1y, t1z;
        if (Math.abs(ny) < 0.90D) { t1x = -nz; t1y = 0.0D; t1z = nx; }
        else { t1x = 0.0D; t1y = nz; t1z = -ny; }
        double inv1 = 1.0D / Math.max(1.0E-8D, Math.sqrt(t1x * t1x + t1y * t1y + t1z * t1z));
        t1x *= inv1; t1y *= inv1; t1z *= inv1;

        double t2x = ny * t1z - nz * t1y;
        double t2y = nz * t1x - nx * t1z;
        double t2z = nx * t1y - ny * t1x;

        double cx = center.x, cy = center.y, cz = center.z;
        double ilx = nx * innerLift, ily = ny * innerLift, ilz = nz * innerLift;
        double olx = nx * outerLift, oly = ny * outerLift, olz = nz * outerLift;

        for (int i = 0; i < segments; i++) {
            float u0 = i / (float) segments;
            float u1 = (i + 1) / (float) segments;
            double a0 = u0 * Math.PI * 2.0D, a1 = u1 * Math.PI * 2.0D;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);
            double d0x = t1x * c0 + t2x * s0, d0y = t1y * c0 + t2y * s0, d0z = t1z * c0 + t2z * s0;
            double d1x = t1x * c1 + t2x * s1, d1y = t1y * c1 + t2y * s1, d1z = t1z * c1 + t2z * s1;
            emitQuadRaw(buf,
                    (float) (cx + d0x * innerR + ilx), (float) (cy + d0y * innerR + ily), (float) (cz + d0z * innerR + ilz), u0, 0.0F,
                    (float) (cx + d1x * innerR + ilx), (float) (cy + d1y * innerR + ily), (float) (cz + d1z * innerR + ilz), u1, 0.0F,
                    (float) (cx + d1x * outerR + olx), (float) (cy + d1y * outerR + oly), (float) (cz + d1z * outerR + olz), u1, 1.0F,
                    (float) (cx + d0x * outerR + olx), (float) (cy + d0y * outerR + oly), (float) (cz + d0z * outerR + olz), u0, 1.0F,
                    r, g, b, a);
        }
    }

    /** Oriented quad with pre-scaled right/up vectors (zero per-vertex Vec3 allocations). */
    public static void emitQuadOriented(BufferBuilder buf, Vec3 c, Vec3 rx, Vec3 uy,
                                        float r, float g, float b, float a) {
        double cx = c.x, cy = c.y, cz = c.z;
        double x0 = cx - rx.x, x1 = cx + rx.x;
        double y0 = cy - rx.y, y1 = cy + rx.y;
        double z0 = cz - rx.z, z1 = cz + rx.z;
        emitQuadRaw(buf,
                (float) (x0 - uy.x), (float) (y0 - uy.y), (float) (z0 - uy.z), 0.0F, 0.0F,
                (float) (x1 - uy.x), (float) (y1 - uy.y), (float) (z1 - uy.z), 1.0F, 0.0F,
                (float) (x1 + uy.x), (float) (y1 + uy.y), (float) (z1 + uy.z), 1.0F, 1.0F,
                (float) (x0 + uy.x), (float) (y0 + uy.y), (float) (z0 + uy.z), 0.0F, 1.0F,
                r, g, b, a);
    }

    /** Spindle with independent front/back tip tint and back length factor. */
    public static void emitSpindleEx(BufferBuilder buf,
                                     double cx, double cy, double cz,
                                     double vx, double vy, double vz,
                                     float radius, float halfLen, double backFactor,
                                     float fr, float fg, float fb, float fa,
                                     float br, float bg, float bb, float ba) {
        double dLenSq = vx * vx + vy * vy + vz * vz;
        double dx, dy, dz;
        if (dLenSq < 1.0E-8D) { dx = 0.0D; dy = -1.0D; dz = 0.0D; }
        else { double inv = 1.0D / Math.sqrt(dLenSq); dx = vx * inv; dy = vy * inv; dz = vz * inv; }

        double ux, uy, uz;
        if (Math.abs(dy) < 0.90D) { ux = -dz; uy = 0.0D; uz = dx; }
        else { ux = 0.0D; uy = dz; uz = -dy; }
        double invU = radius / Math.max(1.0E-8D, Math.sqrt(ux * ux + uy * uy + uz * uz));
        ux *= invU; uy *= invU; uz *= invU;

        double wx = dy * uz - dz * uy;
        double wy = dz * ux - dx * uz;
        double wz = dx * uy - dy * ux;
        double invW = radius / Math.max(1.0E-8D, Math.sqrt(wx * wx + wy * wy + wz * wz));
        wx *= invW; wy *= invW; wz *= invW;

        float fx = (float) (cx + dx * halfLen);
        float fy = (float) (cy + dy * halfLen);
        float fz = (float) (cz + dz * halfLen);
        double backLen = halfLen * backFactor;
        float bx = (float) (cx - dx * backLen);
        float by = (float) (cy - dy * backLen);
        float bz = (float) (cz - dz * backLen);

        float r0x = (float) (cx + ux), r0y = (float) (cy + uy), r0z = (float) (cz + uz);
        float r1x = (float) (cx + wx), r1y = (float) (cy + wy), r1z = (float) (cz + wz);
        float r2x = (float) (cx - ux), r2y = (float) (cy - uy), r2z = (float) (cz - uz);
        float r3x = (float) (cx - wx), r3y = (float) (cy - wy), r3z = (float) (cz - wz);

        for (int i = 0; i < 4; i++) {
            float u0 = i * 0.25F, u1 = (i + 1) * 0.25F;
            float ax, ay, az, cx2, cy2, cz2;
            if (i == 0) { ax = r0x; ay = r0y; az = r0z; cx2 = r1x; cy2 = r1y; cz2 = r1z; }
            else if (i == 1) { ax = r1x; ay = r1y; az = r1z; cx2 = r2x; cy2 = r2y; cz2 = r2z; }
            else if (i == 2) { ax = r2x; ay = r2y; az = r2z; cx2 = r3x; cy2 = r3y; cz2 = r3z; }
            else { ax = r3x; ay = r3y; az = r3z; cx2 = r0x; cy2 = r0y; cz2 = r0z; }
            emitTri(buf, fx, fy, fz, u0, 0.0F, ax, ay, az, u0, 0.35F, cx2, cy2, cz2, u1, 0.35F, fr, fg, fb, fa);
            emitTri(buf, bx, by, bz, u1, 1.0F, cx2, cy2, cz2, u1, 0.35F, ax, ay, az, u0, 0.35F, br, bg, bb, ba);
        }
    }

    /** Per-corner coloured triangle emitter (for acid droplets/strands with per-vertex alpha). */
    public static void emitTriVaried(BufferBuilder buf,
                                     float x0, float y0, float z0, float u0, float v0, float r0, float g0, float b0, float a0,
                                     float x1, float y1, float z1, float u1, float v1, float r1, float g1, float b1, float a1,
                                     float x2, float y2, float z2, float u2, float v2, float r2, float g2, float b2, float a2) {
        buf.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r0, g0, b0, a0);
        buf.addVertex(x1, y1, z1).setUv(u1, v1).setColor(r1, g1, b1, a1);
        buf.addVertex(x2, y2, z2).setUv(u2, v2).setColor(r2, g2, b2, a2);
    }

    /** Per-corner coloured quad (6 indices / two triangles) emitter. */
    public static void emitQuadVaried(BufferBuilder buf,
                                      float x0, float y0, float z0, float u0, float v0, float r0, float g0, float b0, float a0,
                                      float x1, float y1, float z1, float u1, float v1, float r1, float g1, float b1, float a1,
                                      float x2, float y2, float z2, float u2, float v2, float r2, float g2, float b2, float a2,
                                      float x3, float y3, float z3, float u3, float v3, float r3, float g3, float b3, float a3) {
        emitTriVaried(buf, x0, y0, z0, u0, v0, r0, g0, b0, a0,
                x1, y1, z1, u1, v1, r1, g1, b1, a1,
                x2, y2, z2, u2, v2, r2, g2, b2, a2);
        emitTriVaried(buf, x0, y0, z0, u0, v0, r0, g0, b0, a0,
                x2, y2, z2, u2, v2, r2, g2, b2, a2,
                x3, y3, z3, u3, v3, r3, g3, b3, a3);
    }

    // ------------------------------------------------------------------ Debug Wireframes

    public static void drawWireSphere(VertexConsumer vc, Matrix4f mat, Vec3 c, double radius,
                                      int steps, float r, float g, float b, float a) {
        Vec3 x = new Vec3(radius, 0.0D, 0.0D);
        Vec3 y = new Vec3(0.0D, radius, 0.0D);
        Vec3 z = new Vec3(0.0D, 0.0D, radius);
        drawWireCircle(vc, mat, c, x, z, steps, r, g, b, a);
        drawWireCircle(vc, mat, c, x, y, steps, r, g, b, a);
        drawWireCircle(vc, mat, c, y, z, steps, r, g, b, a);
    }

    public static void drawWireCircle(VertexConsumer vc, Matrix4f mat, Vec3 c, Vec3 u, Vec3 v,
                                      int steps, float r, float g, float b, float a) {
        Vec3 prev = c.add(u);
        for (int i = 1; i <= steps; i++) {
            double ang = (i / (double) steps) * Math.PI * 2.0D;
            Vec3 cur = c.add(u.scale(Math.cos(ang))).add(v.scale(Math.sin(ang)));
            drawWireLine(vc, mat, prev, cur, r, g, b, a);
            prev = cur;
        }
    }

    public static void drawWireLine(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b,
                                    float r, float g, float bl, float al) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        float nx = len > 1.0E-6D ? (float) (d.x / len) : 0.0F;
        float ny = len > 1.0E-6D ? (float) (d.y / len) : 1.0F;
        float nz = len > 1.0E-6D ? (float) (d.z / len) : 0.0F;
        vc.addVertex(mat, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, al).setNormal(nx, ny, nz);
        vc.addVertex(mat, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, al).setNormal(nx, ny, nz);
    }
}
