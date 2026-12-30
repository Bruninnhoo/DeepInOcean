#ifndef MINECRAFT_GLOBALS_GLSL
#define MINECRAFT_GLOBALS_GLSL

layout(std140) uniform Globals {
    ivec3 CameraBlockPos;
    float GlintAlpha;
    vec3 CameraOffset;
    float GameTime;
    vec2 ScreenSize;
    int MenuBlurRadius;
    int UseRgss;
    // Added by Ships, see ClientSea. Time of day, sea, speed of the ship, how much its course bends
    vec4 ShipsSea;
    // Ship seen from the camera (X, Z), sine and cosine of where it heads
    vec4 ShipsHull;
    // Big wave: distance of the crest from the ship, where it comes from (X, Z), height
    vec4 ShipsSwell;
    // Where the water and the foam start in the block atlas, in pixels
    vec4 ShipsTextures;
    // Smallest copy of the atlas there is; where the waves go, in eighths of a turn
    vec4 ShipsAtlas;
    // Searchlights seen from the camera, and how strong they are: 0 by day or without power
    vec4 ShipsLamp;
    // Where they point; how strong the lamps on deck are
    vec4 ShipsAim;
    // The shadow below the sea seen from the camera (X, Z), where it heads in radians, and how dark it is: 0 when there is none
    vec4 ShipsShadow;
    // How high what throws it is, seen from the camera, and where its tail is, in radians
    vec4 ShipsBelow;
    // Flashlights seen from the camera, and how far they reach; where they point, and how strong they are: 0 when there is none
    vec4 ShipsTorch[4];
    vec4 ShipsTorchAim[4];
};

#endif
