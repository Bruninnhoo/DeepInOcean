#ifndef SHIPS_WAVES_GLSL
#define SHIPS_WAVES_GLSL

// The same sea as dev.brunodev.ships.Waves: a test compares the numbers.
// Cycles per 1024 blocks along X and Z, cycles per day, height. Phases apart.
const vec4 SHIPS_WAVES[6] = vec4[6](vec4(8, 1, 133, 1.1), vec4(20, 8, 216, 0.25), vec4(30, -26, 294, 0.38), vec4(64, 25, 387, 0.2), vec4(60, -97, 500, 0.1), vec4(170, 75, 640, 0.05));
// An eighth of a turn further
const vec4 SHIPS_DIAGONAL[6] = vec4[6](vec4(5, 6, 133, 1.1), vec4(8, 20, 216, 0.25), vec4(40, 3, 294, 0.38), vec4(28, 63, 387, 0.2), vec4(111, -26, 500, 0.1), vec4(67, 173, 640, 0.05));
const float SHIPS_PHASES[6] = float[6](3.0, 0, 1.3, 4.1, 2.2, 5.5);
const float SHIPS_TAU = 6.28318531;

// Waves.WAKE
const float SHIPS_WAKE[7] = float[7](0.55, 0.9, 50.0, 0.36, 0.15, 0.5, 50.0);

float ships_crest(float a) {
    return exp(-a * a) - 0.4 * exp(-(a + 1.7) * (a + 1.7));
}

// How far the ship itself lifts the water, the same as Waves.wake. l: in the space of the ship, X to its side and Y ahead
float ships_lift(vec2 l) {
    float go = clamp(ShipsSea.z / 0.35, 0.0, 1.0);
    if (go < 0.02 || dot(l, l) > 22500.0) return 0.0;
    float u = clamp((l.y - 10.0) / 18.33, 0.0, 1.0), back = max(0.0, (-20.0 - l.y) / 8.0);
    float side = abs(l.x) - 6.0 * (1.0 - pow(u, 2.3)) * (1.0 - 0.14 * back * back);
    float outside = smoothstep(-0.5, 1.5, max(side, abs(l.y - 0.5) - 27.5));
    if (outside == 0.0) return 0.0;

    float s = 28.0 - l.y, aft = max(-26.5 - l.y, 0.0);
    float h = SHIPS_WAKE[0] * exp(-(l.x * l.x + (l.y - 29.0) * (l.y - 29.0)) / 14.0);
    float x = l.x + 0.5 * ShipsSea.w * aft * aft;
    if (s > 0.0) {
        float middle = 1.2 + s * SHIPS_WAKE[3], wide = 1.6 + s * 0.045;
        h += SHIPS_WAKE[1] * smoothstep(0.0, 24.0, s) * exp(-s / SHIPS_WAKE[2]) * (ships_crest((x - middle) / wide) + ships_crest((-x - middle) / wide));
    }
    h -= SHIPS_WAKE[4] * smoothstep(8.0, 20.0, s) * (1.0 - smoothstep(45.0, 58.0, s)) * exp(-x * x / 100.0);
    float fan = x / (5.0 + aft * 0.3);
    h += SHIPS_WAKE[5] * smoothstep(0.0, 6.0, aft) * exp(-aft / SHIPS_WAKE[6]) * exp(-fan * fan) * sin(SHIPS_TAU * aft / (8.0 + 22.0 * go * go));
    return h * outside * go * go * (1.0 + ShipsSea.y);
}

struct ShipsWater {
    vec3 move;
    vec2 slope;
    float foam;
};

// tile: position within the 1024 blocks; pos: seen from the camera; open: 0 at the shore to 1 out at sea
ShipsWater ships_water(vec2 tile, vec3 pos, float open) {
    ShipsWater r = ShipsWater(vec3(0), vec2(0), 0.0);
    float sea = ShipsSea.y;
    vec2 before = vec2(0);
    // Two directions at a time, mixed while the tide turns from one to the other
    int eighth = int(floor(ShipsAtlas.y));
    float turned = ShipsAtlas.y - float(eighth);
    for (int n = 0; n < 12; n++) {
        int i = n % 6, way = (eighth + n / 6) & 7;
        float part = (n < 6 ? 1.0 - turned : turned) / length(vec2(1.0 - turned, turned));
        if (part < 0.001) continue;
        vec4 w = (way & 1) == 0 ? SHIPS_WAVES[i] : SHIPS_DIAGONAL[i];
        if ((way & 2) != 0) w.xy = vec2(-w.y, w.x);
        if ((way & 4) != 0) w.xy = -w.xy;
        float p = SHIPS_TAU * fract(dot(w.xy, tile) / 1024.0 - w.z * ShipsSea.x) + SHIPS_PHASES[i];
        float a = w.w * sea * open * part;
        float k = length(w.xy);
        vec2 dir = w.xy / k;
        r.move += vec3(dir.x * 0.7 * cos(p), sin(p), dir.y * 0.7 * cos(p)) * a;
        before += a * sin(p + SHIPS_TAU * w.z * vec2(14, 32) / 24000.0);
        r.slope += dir * (SHIPS_TAU * k / 1024.0) * a * cos(p);
    }
    // Crests break, and leave foam where they passed a while ago
    vec3 crest = smoothstep(0.8, 1.6, vec3(r.move.y, before) / max(sea, 0.01)) * vec3(0.85, 0.6, 0.35);
    r.foam = max(crest.x, max(crest.y, crest.z)) * smoothstep(0.15, 0.7, sea);

    vec2 rel = pos.xz - ShipsHull.xy;
    vec2 local = vec2(rel.x * ShipsHull.w + rel.y * ShipsHull.z, -rel.x * ShipsHull.z + rel.y * ShipsHull.w);
    if (ShipsSea.z > 0.0 && dot(local, local) < 22500.0) {
        float lift = ships_lift(local);
        vec2 steep = vec2(ships_lift(local + vec2(0.5, 0)), ships_lift(local + vec2(0, 0.5))) - lift;
        r.move.y += lift * open;
        r.slope += vec2(steep.x * ShipsHull.w - steep.y * ShipsHull.z, steep.x * ShipsHull.z + steep.y * ShipsHull.w) * 2.0 * open;
    }

    if (ShipsSwell.w > 0.0) {
        float hull = length(max(abs(local - vec2(0, 2)) - vec2(6, 30), 0.0));
        float d = dot(rel, ShipsSwell.yz) - ShipsSwell.x;
        float across = dot(rel, vec2(-ShipsSwell.z, ShipsSwell.y));
        float size = ShipsSwell.w * open * exp(-across * across / 2500.0) * (0.1 + 0.9 * smoothstep(0.0, 10.0, hull));
        float top = exp(-d * d / 50.0), dip = 0.3 * exp(-(d + 13.0) * (d + 13.0) / 50.0);
        r.move.y += size * (top - dip);
        r.slope += ShipsSwell.yz * size * (-d * top + (d + 13.0) * dip) / 25.0;
        float behind = d > 0.0 ? 0.7 * exp(-d / 9.0) : 0.0;
        r.foam = max(r.foam, max(smoothstep(0.75, 1.0, top), behind) * smoothstep(1.5, 4.0, size));
    }
    return r;
}

float ships_sun(ShipsWater water) {
    vec3 n = normalize(vec3(-water.slope.x, 1.0, -water.slope.y));
    return clamp(1.0 + (dot(n, vec3(0.487, 0.812, 0.325)) / 0.812 - 1.0) * 1.6, 0.55, 1.5);
}

// Light on the slopes, sky in the distance
vec4 ships_shade(vec4 color, vec3 pos, ShipsWater water) {
    vec3 n = normalize(vec3(-water.slope.x, 1.0, -water.slope.y));
    color.rgb *= ships_sun(water) * (1.0 + clamp(water.move.y * 0.12, -0.15, 0.2));
    if (pos.y < 0.0) {
        float grazing = 1.0 - clamp(dot(-normalize(pos), n), 0.0, 1.0);
        color.rgb = mix(color.rgb, FogColor.rgb, 0.4 * grazing * grazing * grazing * grazing);
    }
    return color;
}

#endif
