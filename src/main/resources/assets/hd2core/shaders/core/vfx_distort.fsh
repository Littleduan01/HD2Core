#version 150

uniform sampler2D Sampler0; // Off-screen copy of the rendered world scene
uniform vec4 DistortMeta;   // x=aspect, y=timeSec, z=waveCount(0..4), w=heatCount(0..4)

// Up to 4 simultaneous radial pressure/refraction shockwaves:
//   WaveGeoN: xy=screenUV, z=ringRadius(aspect-Y), w=bandWidth
//   WaveFxN : x=refractStrength, y=chromaticDispersion, z=rimGlow, w=unused
//   WaveColN: rgb=caustic rim tint, a=unused
uniform vec4 WaveGeo0, WaveGeo1, WaveGeo2, WaveGeo3;
uniform vec4 WaveFx0,  WaveFx1,  WaveFx2,  WaveFx3;
uniform vec4 WaveCol0, WaveCol1, WaveCol2, WaveCol3;

// Up to 4 simultaneous local turbulent heat-haze zones:
//   HeatN: xy=screenUV, z=radius(aspect-Y), w=strength
uniform vec4 Heat0, Heat1, Heat2, Heat3;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void accumulateWave(vec2 uv, float aspect, float timeSec, vec4 geo, vec4 fx, vec4 col,
                    inout vec2 dispAcc, inout vec2 chromaAcc, inout vec3 rimAcc) {
    if (abs(fx.x) < 1e-5 && fx.y < 1e-5 && fx.z < 1e-5) return;
    vec2 delta = uv - geo.xy;
    vec2 ad = vec2(delta.x * aspect, delta.y);
    float dist = length(ad);
    vec2 radial = dist > 1e-4 ? (ad / dist) : vec2(1.0, 0.0);
    vec2 radialUV = vec2(radial.x / aspect, radial.y);

    float r = max(0.004, geo.z);
    float w = max(0.008, geo.w);
    float ring = exp(-pow((dist - r) / w, 2.0));
    float ripple2 = exp(-pow((dist - max(0.0, r - w * 1.45)) / (w * 0.68), 2.0)) * 0.30;
    float profile = ring + ripple2;
    if (profile < 0.005) return;

    float bend = sin(clamp((dist - r) / (w * 1.40), -1.0, 1.0) * 3.14159265) * ring + ripple2 * 0.40;
    dispAcc += radialUV * (bend * fx.x);
    chromaAcc += radialUV * (fx.y * profile);

    if (fx.z > 0.001) {
        float thinRim = pow(ring, 2.8);
        float shimmer = 0.78 + 0.22 * noise2(ad * 24.0 + vec2(timeSec * 5.2, -timeSec * 3.8));
        rimAcc += col.rgb * (thinRim * fx.z * shimmer * 0.24);
    }
}

void accumulateHeat(vec2 uv, float aspect, float timeSec, vec4 heat, inout vec2 dispAcc) {
    if (heat.w < 0.001 || heat.z < 0.005) return;
    vec2 hd = uv - heat.xy;
    vec2 had = vec2(hd.x * aspect, hd.y);
    float d = length(had);
    float mask = exp(-pow(d / max(0.015, heat.z), 2.0));
    if (mask < 0.01) return;
    float nA = noise2(uv * 36.0 + vec2(timeSec * 11.0, -timeSec * 17.0)) - 0.5;
    float nB = noise2(uv * 54.0 + vec2(-timeSec * 9.0, timeSec * 14.0)) - 0.5;
    dispAcc += vec2(nA, nB) * (0.012 * heat.w * mask);
}

void main() {
    vec2 uv = texCoord;
    float aspect = max(0.25, DistortMeta.x);
    float timeSec = DistortMeta.y;
    int wc = int(DistortMeta.z + 0.5);
    int hc = int(DistortMeta.w + 0.5);

    vec2 disp = vec2(0.0);
    vec2 chroma = vec2(0.0);
    vec3 rim = vec3(0.0);

    if (wc > 0) accumulateWave(uv, aspect, timeSec, WaveGeo0, WaveFx0, WaveCol0, disp, chroma, rim);
    if (wc > 1) accumulateWave(uv, aspect, timeSec, WaveGeo1, WaveFx1, WaveCol1, disp, chroma, rim);
    if (wc > 2) accumulateWave(uv, aspect, timeSec, WaveGeo2, WaveFx2, WaveCol2, disp, chroma, rim);
    if (wc > 3) accumulateWave(uv, aspect, timeSec, WaveGeo3, WaveFx3, WaveCol3, disp, chroma, rim);

    if (hc > 0) accumulateHeat(uv, aspect, timeSec, Heat0, disp);
    if (hc > 1) accumulateHeat(uv, aspect, timeSec, Heat1, disp);
    if (hc > 2) accumulateHeat(uv, aspect, timeSec, Heat2, disp);
    if (hc > 3) accumulateHeat(uv, aspect, timeSec, Heat3, disp);

    // Clamp max UV displacement so overlapping barrages never tear screen edges.
    float dLen = length(disp);
    if (dLen > 0.042) {
        disp *= 0.042 / dLen;
    }

    vec2 sampleUV = clamp(uv + disp, vec2(0.001), vec2(0.999));
    vec3 color;
    if (length(chroma) > 0.00025) {
        float cLen = length(chroma);
        if (cLen > 0.012) chroma *= 0.012 / cLen;
        color.r = texture(Sampler0, clamp(sampleUV + chroma, vec2(0.001), vec2(0.999))).r;
        color.g = texture(Sampler0, sampleUV).g;
        color.b = texture(Sampler0, clamp(sampleUV - chroma, vec2(0.001), vec2(0.999))).b;
    } else {
        color = texture(Sampler0, sampleUV).rgb;
    }

    color += min(rim, vec3(0.45));
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
