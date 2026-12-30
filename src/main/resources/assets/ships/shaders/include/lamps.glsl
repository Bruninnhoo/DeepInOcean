#ifndef SHIPS_LAMPS_GLSL
#define SHIPS_LAMPS_GLSL

// What the lamps of the ship do to the world around it at night. The ship itself is lit by Lamps.java, with the same beam.

// How much of the searchlights gets to a point seen from the camera, 0 to 1
float ships_beam(vec3 pos) {
    if (ShipsLamp.w <= 0.0) return 0.0;
    vec3 way = pos - ShipsLamp.xyz;
    float far = max(length(way), 0.01);
    return ShipsLamp.w * smoothstep(0.95, 0.99, dot(way, ShipsAim.xyz) / far) * exp(-far / 90.0);
}

// The deck lamps on the water and the quay close by. rel: seen from the ship, X and Z of the world
float ships_glow(vec2 rel) {
    if (ShipsAim.w <= 0.0) return 0.0;
    vec2 l = vec2(rel.x * ShipsHull.w + rel.y * ShipsHull.z, -rel.x * ShipsHull.z + rel.y * ShipsHull.w);
    float off = length(max(abs(l - vec2(0.0, 2.0)) - vec2(5.0, 22.0), 0.0));
    return ShipsAim.w * 0.3 * exp(-off / 4.5);
}

// The flashlights: how much light they add at a point seen from the camera, 0 to 1. The beam is the one of Silencio
float ships_torches(vec3 pos) {
    if (ShipsTorchAim[0].w <= 0.0) return 0.0;
    vec3 face = cross(dFdx(pos), dFdy(pos));
    float size = length(face);
    face = size > 1e-12 ? face / size : vec3(0.0);
    if (dot(face, pos) > 0.0) face = -face;
    float sum = 0.0;
    for (int i = 0; i < 4; i++) {
        if (ShipsTorchAim[i].w <= 0.0) break;
        if (ShipsTorchAim[i].w > 1.5) continue;   // fire
        vec3 way = pos - ShipsTorch[i].xyz;
        float far = max(length(way), 0.01);
        way /= far;
        float angle = degrees(acos(clamp(dot(way, ShipsTorchAim[i].xyz), -1.0, 1.0)));
        // A strong middle, the ring of the reflector, and a wide faint halo
        float core = 1.0 - smoothstep(4.0, 21.0, angle);
        float ring = exp(-pow((angle - 17.0) / 2.6, 2.0)) * 0.10;
        float halo = (1.0 - smoothstep(14.0, 46.0, angle)) * 0.10;
        float reach = 1.0 - smoothstep(ShipsTorch[i].w * 0.75, ShipsTorch[i].w, far);
        sum += (core * core + ring + halo) * reach / (1.0 + far * far / 160.0) * ShipsTorchAim[i].w * mix(0.25, 1.0, max(dot(face, -way), 0.0));
    }
    // Not on the hand that holds it: that one is drawn right at the eye
    return min(sum * 1.5, 1.0) * smoothstep(0.6, 1.2, length(pos));
}

const vec3 SHIPS_TORCH_COLOR = vec3(1.0, 0.93, 0.78);

// Fire: light all around it, see Smoke.java
vec3 ships_fires(vec3 pos) {
    float sum = 0.0;
    for (int i = 0; i < 4; i++) {
        if (ShipsTorchAim[i].w <= 0.0) break;
        if (ShipsTorchAim[i].w < 1.5) continue;
        float near = 1.0 - clamp(length(pos - ShipsTorch[i].xyz) / ShipsTorch[i].w, 0.0, 1.0);
        sum += (ShipsTorchAim[i].w - 2.0) * near * near;
    }
    return min(sum, 1.0) * vec3(1.0, 0.58, 0.24);
}

// It only adds where there is not enough light already
vec3 ships_lit(vec3 light, float torches) {
    return light + torches * SHIPS_TORCH_COLOR * max(1.0 - light, 0.0);
}

#endif
