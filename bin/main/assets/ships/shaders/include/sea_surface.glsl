#ifndef SHIPS_SEA_SURFACE_GLSL
#define SHIPS_SEA_SURFACE_GLSL

// What the moving water looks like, pixel by pixel: textures/block/sea.png and sea_foam.png, painted by tools/SeaTexture.
// Both are 8 blocks wide and lie in the world, so foam stays where it was made while waves and ship go on.
const int SHIPS_PICTURE = 128;

// px: pixel of the sea, 16 to a block
float ships_texel(sampler2D atlas, vec2 start, ivec2 px, int lod) {
    return texelFetch(atlas, (ivec2(start) + (px & (SHIPS_PICTURE - 1))) >> lod, lod).r;
}

// How much foam the ship makes, 0 to 1. rel: seen from the ship, X and Z of the world
float ships_wake(vec2 rel, float sea) {
    vec2 l = vec2(rel.x * ShipsHull.w + rel.y * ShipsHull.z, -rel.x * ShipsHull.z + rel.y * ShipsHull.w);
    if (dot(l, l) > 22500.0 || ShipsHull.z == 0.0 && ShipsHull.w == 0.0) return 0.0;
    float go = clamp(ShipsSea.z / 0.35, 0.0, 1.0), aft = -26.5 - l.y;
    // The hull at the waterline, as ShipModel.halfWidth
    float u = clamp((l.y - 10.0) / 18.33, 0.0, 1.0), back = max(0.0, (-20.0 - l.y) / 8.0);
    float side = abs(l.x) - 6.0 * (1.0 - pow(u, 2.3)) * (1.0 - 0.14 * back * back);
    float off = length(max(vec2(side, abs(l.y - 0.5) - 27.5), 0.0));
    float foam = exp(-off * 1.3) * min(0.25 + 0.45 * sea + 0.5 * go, 1.0);
    // Pushed aside by the bow
    float s = 27.5 - l.y;
    if (s > 0.0) {
        float bent = max(aft, 0.0);
        float arm = abs(abs(l.x + 0.5 * ShipsSea.w * bent * bent) - 1.2 - s * 0.36) / (0.7 + s * 0.045);
        foam = max(foam, go * exp(-arm * arm) * exp(-s / 32.0) * 0.95);
    }
    // Churned up by the propeller, along the way the ship came
    if (aft > 0.0) {
        float x = abs(l.x + 0.5 * ShipsSea.w * aft * aft), wide = 4.2 + aft * 0.05;
        foam = max(foam, go * (1.0 - smoothstep(wide * 0.6, wide + 1.0, x)) * exp(-aft / 45.0) * 0.95);
    }
    return foam;
}

// How dark the huge thing below makes the sea there, 0 to 1, and in y how close that is to its outline. pos: the surface, seen from the camera; tile: where in the world.
// It hangs in the deep and is not painted on the water: the line of sight bends at the surface, never flatter than 41 degrees, and meets its body down there.
vec2 ships_shadow(vec3 pos, vec2 tile) {
    if (pos.y > -0.05) return vec2(0);   // from below there is nothing to see through
    vec3 sight = normalize(pos);
    float turn = ShipsSea.x * 6.28318531 * 300.0;
    // The swell makes it waver, the more the deeper it is
    float deep = max(pos.y - ShipsBelow.x, 0.0);
    vec2 waver = 0.035 * vec2(sin(tile.y * 0.49 + turn * 2.0) + 0.6 * sin(tile.x * 0.83 - turn * 3.0), sin(tile.x * 0.54 - turn * 2.0) + 0.6 * sin(tile.y * 0.77 + turn * 3.0)) * min(1.0, 0.4 + ShipsSea.y);
    vec2 flat_ = sight.xz / 1.33 + waver;
    vec3 ray = normalize(vec3(flat_.x, -sqrt(max(1.0 - dot(flat_, flat_), 0.1)), flat_.y));

    // In its own space, in blocks of its model (Leviathan): x across, y up, z along
    float s = sin(ShipsShadow.z), c = cos(ShipsShadow.z);
    vec3 o = vec3(pos.x - ShipsShadow.x, pos.y - ShipsBelow.x, pos.z - ShipsShadow.y) / 1.2;
    o = vec3(o.x * c - o.z * s, o.y, o.x * s + o.z * c);
    vec3 d = vec3(ray.x * c - ray.z * s, ray.y, ray.x * s + ray.z * c);
    vec3 plane = o + d * (max(o.y, 0.0) / -d.y);   // where the sight crosses the height of its middle
    if (abs(plane.z) > 60.0 || abs(plane.x) > 45.0) return vec2(0);
    // The tail swings as that of the model does
    float back = clamp((8.0 - plane.z) / 40.0, 0.0, 1.2);
    float swing = 4.2 * back * back * sin(plane.z * 0.085 + ShipsBelow.y) + 0.25 * sin(ShipsBelow.y);
    o.x -= swing;
    plane.x -= swing;

    // The body is round: how close the sight comes to the line through its middle
    float near = max(-dot(o.xy, d.xy) / max(dot(d.xy, d.xy), 0.01), 0.0);
    vec3 body = o + d * near;
    float z = body.z;
    float wide = z > 8.0 ? 5.6 * pow(clamp((33.0 - z) / 25.0, 0.0, 1.0), 0.55) : 0.3 + 5.4 * smoothstep(-34.0, 5.0, z);
    float edge = max(length(body.xy) - wide, max(z - 32.5, -33.0 - z));
    // The fins are flat
    float x = abs(plane.x);
    float fin = max(abs(plane.z - 4.0 + (x - 4.6) * 1.17) - 3.4 * (1.0 - x / 17.0), x - 14.0);
    float small = max(abs(plane.z + 13.0 + (x - 2.6) * 1.5) - 1.6 * (1.0 - x / 9.0), x - 6.6);
    float fluke = max(abs(plane.z + 30.0 + x * 0.88) - 2.5 * (1.0 - x / 10.0), x - 8.0);
    edge = min(edge, min(fin, min(small, fluke)));

    // The more water between, the softer and the paler; and flat on the water the sky is brighter than anything below
    float way = deep / -ray.y, soft = 0.7 + 0.13 * way;
    float seen = exp(-way * 0.016) * (1.0 - 0.8 * pow(1.0 - clamp(-sight.y, 0.0, 1.0), 5.0)) * ShipsShadow.w;
    return vec2(1.0 - smoothstep(-soft, soft, edge), exp(-edge * edge / (3.0 + soft * soft))) * seen;
}

// texel: the game's water; tinted: color of the water there, with light; at: where on the sea (X, Z), openness, foam of the waves;
// rel: seen from the ship; pos: seen from the camera; light: how bright foam is there; size: blocks of sea per pixel of the screen
vec4 ships_surface(sampler2D atlas, vec4 texel, vec4 tinted, vec4 at, vec2 rel, vec3 pos, vec3 light, vec2 size) {
    float far = log2(max(max(size.x, size.y) * 16.0, 1.0));
    int lod = int(min(far + 0.5, ShipsAtlas.x));
    ivec2 px = ivec2(floor(at.xy * 16.0));
    vec2 middle = (vec2(px) + 0.5) / 16.0 - at.xy;
    float sea = ShipsSea.y;

    // Two layers of ripples across each other. Whole rounds a day, so nothing jumps at midnight
    ivec2 a = px + ivec2(floor(ShipsSea.x * 128.0 * vec2(-46, -21))), b = px.yx + ivec2(floor(ShipsSea.x * 128.0 * vec2(33, -38))) + 57;
    float ripple = (ships_texel(atlas, ShipsTextures.xy, a, lod) + ships_texel(atlas, ShipsTextures.xy, b, lod)) * 0.5;
    float gray = 0.69 + (ripple - 0.69) * 1.5;
    vec4 color = mix(texel, vec4(vec3(gray), 0.706), smoothstep(0.0, 0.3, at.z)) * tinted;
    // Pixels that catch the light
    color.rgb += light * 0.22 * smoothstep(0.79, 0.84, ripple) * smoothstep(0.0, 0.3, at.z) * (1.0 - smoothstep(0.5, 2.0, far));

    // Something huge below: no light comes back from there, and at night the disturbed water glimmers around it
    if (ShipsShadow.w > 0.0) {
        vec2 below = ships_shadow(pos, at.xy);
        color.rgb = mix(color.rgb, color.rgb * vec3(0.10, 0.15, 0.17), below.x);
        color.a = mix(color.a, 0.97, below.x);
        float night = 1.0 - smoothstep(0.1, 0.45, max(light.r, max(light.g, light.b)));
        color.rgb += vec3(0.02, 0.15, 0.13) * below.y * night * (0.35 + 0.65 * smoothstep(0.62, 0.8, ripple));
    }

    // How much of the water is foam here
    float shore = (1.0 - smoothstep(0.0, 0.35, at.z)) * smoothstep(0.12, 0.5, sea) * (0.5 + 0.2 * sin(ShipsSea.x * 6.28318531 * 300.0 + (at.x + at.y) * 0.4));
    float patches = ships_texel(atlas, ShipsTextures.zw, (px >> 2) + 31, max(lod - 2, 0));
    float waves = max(at.w, 0.09 * smoothstep(0.4, 1.0, sea) * at.z) * (0.6 + 0.8 * patches);
    float wake = ships_wake(rel + middle, sea) * (0.85 + 0.3 * patches);
    float foam = min(1.0 - (1.0 - min(waves, 1.0)) * (1.0 - min(wake, 1.0)) * (1.0 - shore), 0.94);
    if (foam <= 0.01) return color;

    float over = ships_texel(atlas, ShipsTextures.zw, px, lod) - (1.0 - foam);
    float white = over <= 0.0 ? 0.0 : over < 0.1 ? 0.5 : 0.92;
    white = mix(white, foam * 0.85, smoothstep(1.0, 3.0, far));   // far away the bubbles are smaller than a pixel
    color.rgb = mix(color.rgb, light * vec3(0.93, 0.975, 1.0), white);
    color.a = mix(color.a, 0.96, white);
    return color;
}

#endif
