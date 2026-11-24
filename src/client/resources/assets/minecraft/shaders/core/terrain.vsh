#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

vec4 minecraft_sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp((uv / 256.0) + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}

void main() {
    int alphaByte = int(Color.a * 255.0 + 0.5);
    bool hasWind = (alphaByte == 254);

    vec3 localPos = Position;
    if (hasWind) {
        vec3 worldPos = Position + vec3(ChunkPosition);
        // Синхронизированная с AtmosphereRenderer волна порывов и единого направления ветра по GameTime
        float windCycle = GameTime * 6.2831853;
        float windAngle = 0.54 + 0.16 * sin(windCycle * 38.0);
        vec2 windDir = vec2(cos(windAngle), sin(windAngle));

        float gustWave = 0.45 + 0.55 * (0.65 * sin(windCycle * 152.0) + 0.35 * sin(windCycle * 317.0 + 1.1));
        float localGust = 0.85 + 0.15 * sin(windCycle * 152.0 + worldPos.x * 0.07 + worldPos.z * 0.05);
        float windIntensity = clamp(gustWave * localGust, 0.15, 1.15);

        float flutter = sin(windCycle * 420.0 + worldPos.x * 0.82 + worldPos.z * 0.56 + worldPos.y * 0.42);
        float crossFlutter = cos(windCycle * 305.0 + worldPos.z * 0.88 - worldPos.x * 0.47 + worldPos.y * 0.34);
        float lean = 0.038 * windIntensity;
        float amp = 0.044 * windIntensity;
        localPos.x += windDir.x * lean + flutter * amp;
        localPos.z += windDir.y * lean + crossFlutter * amp * 0.88;
    }

    vec3 pos = localPos + (ChunkPosition - CameraBlockPos) + CameraOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    float outAlpha = alphaByte == 254 ? 1.0 : Color.a;
    vertexColor = vec4(Color.rgb, outAlpha) * minecraft_sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
}
