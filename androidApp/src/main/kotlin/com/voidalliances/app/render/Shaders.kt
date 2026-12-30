package com.voidalliances.app.render

/**
 * GLSL ES 3.0 shader sources for the 3D scenes.
 *
 * All shaders are self-contained (no #include), use explicit attribute
 * locations and only core GLES 3.0 features. They are deliberately kept as
 * Kotlin constants so the render layer has no asset-loading dependency; moving
 * them to `assets/shaders` later is a one-line change in the renderers.
 */
object Shaders {

    // ------------------------------------------------------------- space backdrop

    const val SPACE_BG_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;

out vec2 vUv;

void main() {
    vUv = aPos.xy * 0.5 + 0.5;
    gl_Position = vec4(aPos.xy, 0.9999, 1.0);
}
"""

    const val SPACE_BG_FRAG = """#version 300 es
precision highp float;

in vec2 vUv;

uniform vec2  uParallax;
uniform float uAspect;
uniform float uZoom;
uniform float uTime;
// [V67a] Детализация процедурного фона: 0.0 (Эконом/Низкое), 0.5 (Среднее), 1.0 (Высокое).
uniform float uBgDetail;

out vec4 fragColor;

float bgHash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

vec2 bgHash22(vec2 p) {
    float n = bgHash21(p);
    return vec2(n, bgHash21(p + n * 19.37 + 7.13));
}

float bgNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = bgHash21(i);
    float b = bgHash21(i + vec2(1.0, 0.0));
    float c = bgHash21(i + vec2(0.0, 1.0));
    float d = bgHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// [V65b] Лёгкий 2-октавный fbm для мобильного GPU (без тяжёлых циклов).
float bgFbm2(vec2 p) {
    return 0.62 * bgNoise2(p) + 0.38 * bgNoise2(p * 2.07 + vec2(11.7, 5.3));
}

vec3 starTint(float t) {
    if (t < 0.60) return vec3(0.86, 0.94, 1.00);
    if (t < 0.86) return vec3(0.54, 0.82, 1.00);
    if (t < 0.95) return vec3(1.00, 0.90, 0.72);
    return vec3(1.00, 0.74, 0.46);
}

vec3 starLayer(vec2 coord, float density, float threshold, float sizeBase, float brightness, float twinkleAmt, float flareBoost) {
    vec2 g = coord * density;
    vec2 id = floor(g);
    float rnd = bgHash21(id + density * 0.13);
    if (rnd < threshold) return vec3(0.0);

    vec2 gv = fract(g);
    vec2 jitter = 0.16 + 0.68 * bgHash22(id + vec2(13.7, 29.1));
    vec2 delta = gv - jitter;
    float d2 = dot(delta, delta);
    float size = sizeBase * (0.55 + 0.85 * fract(rnd * 37.3));
    if (d2 > size * size * 14.0) return vec3(0.0);

    float d = sqrt(d2);
    float core = exp(-d2 / max(size * size * 0.20, 1e-5));
    float halo = exp(-d / max(size * 0.92, 1e-4)) * (0.28 + flareBoost * 0.36);
    float cross = flareBoost > 0.01
        ? (exp(-abs(delta.x) / max(size * 0.24, 1e-4)) * exp(-abs(delta.y) / max(size * 2.1, 1e-4))
         + exp(-abs(delta.y) / max(size * 0.24, 1e-4)) * exp(-abs(delta.x) / max(size * 2.1, 1e-4))) * flareBoost * 0.24
        : 0.0;
    float tw = 1.0 - twinkleAmt + twinkleAmt * (0.5 + 0.5 * sin(uTime * (0.65 + fract(rnd * 17.0) * 1.05) + rnd * 62.8));
    float lum = (core + halo + cross) * brightness * (0.52 + 0.48 * fract(rnd * 91.7)) * tw;
    return starTint(fract(rnd * 53.1)) * lum;
}

void main() {
    vec2 centered = (vUv - 0.5) * vec2(uAspect, 1.0);

    // [V65b] Глубокий космос в духе Visor HUD Concept: насыщенный тёмно-синий градиент + мягкая виньетка.
    vec3 deepDark = vec3(0.008, 0.020, 0.048);
    vec3 deepMid  = vec3(0.022, 0.062, 0.122);
    float diagGrad = clamp(vUv.x * 0.58 + (1.0 - vUv.y) * 0.42, 0.0, 1.0);
    float radialVig = 1.0 - smoothstep(0.22, 1.18, length(vUv - vec2(0.50, 0.48)) * 1.30);
    vec3 color = mix(deepDark, deepMid, diagGrad * 0.58 + radialVig * 0.42);

    // Главный объёмный диагональный рукав сине-бирюзовой туманности (снизу-слева -> вверх-вправо).
    vec2 nebCoord = centered * (0.82 + 0.14 * uZoom) + uParallax * 0.04;
    float diagAxis = dot(nebCoord, vec2(-0.46, 0.89));
    float diagBand = exp(-diagAxis * diagAxis * 2.55);
    float cloudA = bgFbm2(nebCoord * 1.35 + vec2(2.3, -1.7));
    float cloudB = uBgDetail >= 0.75
        ? bgFbm2(nebCoord * 2.50 - vec2(4.1, 3.2) + cloudA * 0.55)
        : bgNoise2(nebCoord * 2.35 - vec2(4.1, 3.2) + cloudA * 0.45);
    float dustRift = uBgDetail >= 0.25
        ? smoothstep(0.32, 0.72, bgNoise2(nebCoord * 3.1 + vec2(-1.8, 4.4)))
        : 0.58;
    float nebulaMask = diagBand * smoothstep(0.24, 0.84, cloudA * 0.62 + cloudB * 0.38);
    vec3 nebDeep = vec3(0.048, 0.165, 0.295);
    vec3 nebTeal = vec3(0.115, 0.345, 0.495);
    vec3 nebCyan = vec3(0.185, 0.465, 0.610);
    vec3 nebColor = mix(nebDeep, nebTeal, smoothstep(0.32, 0.72, cloudB));
    nebColor = mix(nebColor, nebCyan, smoothstep(0.60, 0.90, cloudA * cloudB * 1.65) * 0.55);
    color += nebColor * nebulaMask * (0.60 + 0.30 * dustRift);
    // [V65f] Смягчённый пылевой разлом без мутного затемнения прямо за центральной звездой.
    color *= 1.0 - diagBand * (1.0 - dustRift) * 0.10;

    // Вторая мягкая туманность поперёк кадра (только на высоком качестве, экономим ALU на СРЕДНЕЕ/ЭКОНОМ).
    if (uBgDetail >= 0.75) {
        vec2 softCoord = centered * (0.68 + 0.10 * uZoom) + uParallax * 0.025;
        float softAxis = dot(softCoord, vec2(0.55, 0.83));
        float softBand = exp(-(softAxis + 0.18) * (softAxis + 0.18) * 2.15);
        float cloudC = bgFbm2(softCoord * 0.95 + vec2(-6.2, 1.4) + cloudA * 0.28);
        float softMask = softBand * smoothstep(0.26, 0.84, cloudC) * 0.40;
        vec3 nebIndigo = vec3(0.068, 0.155, 0.325);
        color += mix(nebDeep, nebIndigo, 0.45) * softMask;
    }

    // Детерминированные слои звёзд (на ЭКОНОМ отключаем самый мелкий дальний слой).
    vec2 pMid  = centered * (0.88 + 0.12 * uZoom) + uParallax * 0.11;
    vec2 pNear = centered * (0.82 + 0.18 * uZoom) + uParallax * 0.18;
    if (uBgDetail >= 0.25) {
        vec2 pFar = centered * (0.94 + 0.06 * uZoom) + uParallax * 0.05;
        color += starLayer(pFar, 30.0, 0.74, 0.050, 0.36, 0.05, 0.0);
    }
    color += starLayer(pMid,  16.0, 0.83, 0.058, 0.66, 0.10, 0.18);
    color += starLayer(pNear,  6.8, 0.92, 0.074, 1.08, 0.16, 0.85);

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
"""

    // ------------------------------------------------------------------ planet

    const val PLANET_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vLocalPos;
out vec3 vWorldTangent;
out vec2 vUv;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    mat3 normalMat = mat3(uModel);
    vNormal = normalMat * aNormal;
    vLocalPos = aPos;
    // Analytical sphere tangent along +u (east): (-z, 0, x), with pole fallback.
    vec3 localTan = vec3(-aPos.z, 0.0, aPos.x);
    float tanLen = length(localTan);
    localTan = tanLen > 1e-4 ? (localTan / tanLen) : vec3(1.0, 0.0, 0.0);
    vWorldTangent = normalMat * localTan;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val PLANET_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vLocalPos;
in vec3 vWorldTangent;
in vec2 vUv;

uniform int   uBiome;      // 0 terran, 1 volcanic, 2 ice, 3 gas, 4 desert, 5 toxic, 6 barren, 7 crystal
uniform float uTime;
uniform float uSeed;
uniform vec3  uLightDir;      // свет звезды в системе
uniform vec3  uLightDirBase;  // [V43-final] «геройский» свет БАЗЫ в мире
uniform float uBaseBlend;     // [V43-final] 0 = СИСТЕМА, 1 = БАЗА
uniform float uAmbient;       // [V44] ambient БАЗЫ из тюнера (0 = дефолт 0.14)
uniform vec3  uCameraPos;
uniform vec3  uAtmosphere;

// Baked 2:1 equirectangular maps (Phase 2):
//   unit 0: uDayMap (2K albedo)
//   unit 1: uNormalMap (1K tangent-space OpenGL +Y up)
//   unit 2: uMaskMap (1K lossless RGB: R=spec, G=colonized_lights, B=natural_emissive)
uniform int       uHasTexture;
uniform int       uHasNormal;
uniform int       uHasMask;
uniform int       uIsColonized;
uniform sampler2D uDayMap;
uniform sampler2D uNormalMap;
uniform sampler2D uMaskMap;
uniform float     uEmissiveStrength;
uniform float     uNormalStrength;
uniform vec3      uColonyLightColor;
uniform vec3      uNaturalGlowColor;
uniform vec3      uKeyLightColor;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.11, 0.37, 0.71));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash31(i + vec3(0,0,0)), hash31(i + vec3(1,0,0)), f.x),
            mix(hash31(i + vec3(0,1,0)), hash31(i + vec3(1,1,0)), f.x), f.y),
        mix(mix(hash31(i + vec3(0,0,1)), hash31(i + vec3(1,0,1)), f.x),
            mix(hash31(i + vec3(0,1,1)), hash31(i + vec3(1,1,1)), f.x), f.y),
        f.z);
}

float fbm3(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        sum += amp * noise3(p);
        p = p * 2.07 + 11.3;
        amp *= 0.5;
    }
    return sum;
}

float ridged(vec3 p) {
    return 1.0 - abs(noise3(p) * 2.0 - 1.0);
}

void main() {
    vec3 n = normalize(vNormal);
    vec3 p = normalize(vLocalPos);
    vec3 viewDir = normalize(uCameraPos - vWorldPos);
    // [V46] Единое направление света L для диффузии, блика, терминатора и
    // атмосферного ореола: в СИСТЕМЕ — звезда (`uLightDir`), на БАЗЕ —
    // динамический свет тюнера (`uLightDirBase`, без принудительного переворота).
    float lightMix = smoothstep(0.0, 1.0, clamp(uBaseBlend, 0.0, 1.0));
    vec3 Lsys = normalize(uLightDir);
    vec3 L = lightMix <= 0.001
        ? Lsys
        : normalize(mix(Lsys, normalize(uLightDirBase + vec3(0.0001)), lightMix));

    vec3 albedo = vec3(0.2);
    vec3 emission = vec3(0.0);
    float specular = 0.0;
    float roughness = 0.7;

    // Baked maps override the procedural albedo; UV is flipped because the
    // sphere mesh uses +v at the north pole while bitmap row 0 is the north.
    vec2 texUv = vec2(vUv.x, 1.0 - vUv.y);
    vec3 geomN = n;
    vec3 packedMask = vec3(0.0);
    // [V65b] Не вычисляем тяжёлый 5-октавный 3D-шум `fbm3`, если планета использует
    // запечённую WebP-карту (`uHasTexture == 1`): экономим ~90% ALU на пиксель GPU.
    if (uHasTexture == 1) {
        albedo = texture(uDayMap, texUv).rgb;
        if (uHasNormal == 1 && uNormalStrength > 0.001) {
            vec3 rawT = vWorldTangent - geomN * dot(geomN, vWorldTangent);
            float tLen = length(rawT);
            vec3 T = tLen > 1e-5 ? rawT / tLen : vec3(1.0, 0.0, 0.0);
            vec3 rawB = cross(T, geomN);
            float bLen = length(rawB);
            vec3 B = bLen > 1e-5 ? rawB / bLen : vec3(0.0, 0.0, 1.0);
            vec3 nMap = texture(uNormalMap, texUv).rgb * 2.0 - 1.0;
            nMap.xy *= uNormalStrength;
            vec3 nPerturbed = T * nMap.x + B * nMap.y + geomN * max(nMap.z, 0.001);
            float npLen = length(nPerturbed);
            n = npLen > 1e-5 ? nPerturbed / npLen : geomN;
        }
        vec3 rawH = L + viewDir;
        float hLen = length(rawH);
        vec3 H = hLen > 1e-5 ? rawH / hLen : viewDir;
        float ndh = max(dot(n, H), 0.0001);
        float specNdl = smoothstep(-0.04, 0.30, max(dot(geomN, L), 0.0));
        if (uHasMask == 1) {
            packedMask = texture(uMaskMap, texUv).rgb;
            float specMask = packedMask.r;
            // [V65b] Широкий мягкий шероховатый блик океанов без жёсткого точечного пятна в центре.
            float specTight = pow(ndh, 18.0) * 0.34;
            float specBroad = pow(ndh, 6.0) * 0.11;
            specular = specMask * (specTight + specBroad) * specNdl;
            roughness = mix(0.88, 0.34, specMask);
        } else {
            specular = 0.04 * pow(ndh, 10.0) * specNdl;
            roughness = 0.85;
        }
    } else if (uBiome == 0) {
        // ---- TERRAN: continents, oceans, polar caps -------------------------
        float h = fbm3(p * 3.1 + uSeed);
        float hi = fbm3(p * 9.0 + uSeed * 2.0);
        float land = smoothstep(0.51, 0.57, h + hi * 0.10);
        vec3 ocean = mix(vec3(0.015, 0.06, 0.16), vec3(0.02, 0.30, 0.48), h * 1.4);
        vec3 ground = mix(vec3(0.10, 0.24, 0.10), vec3(0.42, 0.38, 0.24), hi);
        ground = mix(ground, vec3(0.30, 0.36, 0.20), smoothstep(0.4, 0.7, h));
        albedo = mix(ocean, ground, land);
        float ice = smoothstep(0.78, 0.92, abs(p.y) + hi * 0.05);
        albedo = mix(albedo, vec3(0.88, 0.93, 1.0), ice);
        specular = (1.0 - land) * pow(max(dot(reflect(-L, n), viewDir), 0.0), 18.0) * 0.42;
        roughness = mix(0.34, 0.9, land);
    } else if (uBiome == 1) {
        // ---- VOLCANIC: basalt crust + emissive lava fissures ----------------
        float crust = fbm3(p * 5.0 + uSeed);
        float r1 = ridged(p * 4.5 + uSeed * 1.7);
        float r2 = ridged(p * 11.0 + uSeed * 3.1);
        float fissure = smoothstep(0.78, 0.97, r1) * (0.55 + 0.45 * r2);
        float glowPulse = 0.65 + 0.35 * sin(uTime * 1.8 + crust * 12.0);
        albedo = mix(vec3(0.055, 0.045, 0.05), vec3(0.20, 0.13, 0.11), crust);
        emission = vec3(1.0, 0.24, 0.03) * fissure * 2.6 * glowPulse;
        albedo = mix(albedo, vec3(0.35, 0.06, 0.02), fissure * 0.7);
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 16.0) * 0.30;
        roughness = 0.85;
    } else if (uBiome == 2) {
        // ---- ICE: pale blue sheet with cracks and frost ---------------------
        float sheet = fbm3(p * 3.4 + uSeed);
        float cracks = smoothstep(0.86, 0.98, ridged(p * 9.0 + uSeed));
        albedo = mix(vec3(0.55, 0.72, 0.86), vec3(0.86, 0.94, 1.0), sheet);
        albedo = mix(albedo, vec3(0.30, 0.50, 0.72), cracks * 0.7);
        float frost = smoothstep(0.55, 0.9, sheet);
        albedo += vec3(0.08) * frost;
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 22.0) * 0.45;
        roughness = 0.35;
    } else if (uBiome == 3) {
        // ---- GAS GIANT: banded atmosphere with storm vortices ---------------
        float warp = fbm3(p * 2.2 + uSeed) * 2.2;
        float band = sin(p.y * 26.0 + warp);
        float band2 = sin(p.y * 61.0 + warp * 1.7);
        vec3 a = vec3(0.52, 0.38, 0.22);
        vec3 b = vec3(0.88, 0.78, 0.58);
        vec3 c = vec3(0.30, 0.22, 0.18);
        albedo = mix(a, b, smoothstep(-0.6, 0.8, band));
        albedo = mix(albedo, c, smoothstep(0.4, 0.95, band2) * 0.35);
        float storm = smoothstep(0.82, 0.98, fbm3(p * 4.0 + vec3(uSeed, 2.0, 6.0)));
        albedo = mix(albedo, vec3(0.78, 0.34, 0.18), storm * 0.7);
        specular = 0.0;
        roughness = 0.95;
    } else if (uBiome == 4) {
        // ---- DESERT: dunes, dust and sun-bleached rock ----------------------
        float dunes = fbm3(p * 4.2 + uSeed);
        float stripes = sin(p.x * 34.0 + p.z * 18.0 + dunes * 9.0) * 0.5 + 0.5;
        albedo = mix(vec3(0.48, 0.30, 0.16), vec3(0.82, 0.63, 0.36), dunes);
        albedo = mix(albedo, vec3(0.62, 0.42, 0.23), stripes * 0.35);
        float rock = smoothstep(0.7, 0.95, fbm3(p * 7.0 + 3.0));
        albedo = mix(albedo, vec3(0.30, 0.20, 0.14), rock * 0.5);
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 12.0) * 0.15;
        roughness = 0.9;
    } else if (uBiome == 5) {
        // ---- TOXIC: acid seas, corrosive haze and bubbling pools ------------
        float goo = fbm3(p * 3.6 + uSeed);
        float veins = smoothstep(0.62, 0.92, ridged(p * 7.5 + uSeed * 1.3));
        albedo = mix(vec3(0.06, 0.10, 0.04), vec3(0.30, 0.48, 0.12), goo);
        albedo = mix(albedo, vec3(0.46, 0.75, 0.18), smoothstep(0.42, 0.66, goo));
        albedo = mix(albedo, vec3(0.16, 0.34, 0.10), veins * 0.45);
        float glowPulse = 0.7 + 0.3 * sin(uTime * 1.2 + goo * 9.0);
        emission = vec3(0.35, 0.95, 0.18) * smoothstep(0.78, 0.97, goo) * 0.7 * glowPulse;
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 20.0) * 0.30;
        roughness = 0.55;
    } else if (uBiome == 6) {
        // ---- BARREN: cratered grey rock with fine regolith dust -------------
        float rock = fbm3(p * 5.5 + uSeed);
        float craters = smoothstep(0.80, 0.98, ridged(p * 8.0 + uSeed * 2.2));
        albedo = mix(vec3(0.20, 0.20, 0.21), vec3(0.52, 0.50, 0.48), rock);
        albedo = mix(albedo, vec3(0.12, 0.12, 0.13), craters * 0.55);
        albedo += vec3(0.05) * smoothstep(0.55, 0.9, fbm3(p * 13.0));
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 8.0) * 0.08;
        roughness = 0.95;
    } else {
        // ---- CRYSTAL: faceted crystal fields lit from within ----------------
        float facets = abs(noise3(p * 11.0 + uSeed) * 2.0 - 1.0);
        float veins = smoothstep(0.55, 0.95, ridged(p * 6.0 + uSeed));
        albedo = mix(vec3(0.12, 0.18, 0.34), vec3(0.55, 0.72, 0.95), 1.0 - facets);
        albedo = mix(albedo, vec3(0.78, 0.88, 1.0), veins * 0.55);
        float shimmer = 0.7 + 0.3 * sin(uTime * 2.0 + facets * 14.0);
        emission = vec3(0.38, 0.62, 1.0) * veins * 0.85 * shimmer;
        specular = pow(max(dot(reflect(-L, n), viewDir), 0.0), 28.0) * 0.48;
        roughness = 0.30;
    }

    float rawNdlGeom = dot(geomN, L);
    float rawNdl = dot(n, L);
    // [V65b] Смягчённый терминатор: ледяные миры (QIRIL 1) не режутся жёстким серпом,
    // а тёмные миры (SABLE 4) не проваливаются в глухой чёрный силуэт.
    float term = smoothstep(-0.24, 0.78, rawNdl) * smoothstep(-0.30, 0.18, rawNdlGeom);
    float rim = pow(max(1.0 - max(dot(geomN, viewDir), 0.0), 0.0001), 3.0);
    // 0 on the day side, 1 once the surface turns past the terminator.
    // Written with ascending edges: smoothstep(edge0 > edge1) is undefined in GLSL ES.
    float nightSide = smoothstep(0.02, 0.36, -rawNdlGeom);

    // [V65b] Мягкий hemisphere-ambient + космический fill: теневая сторона читается
    // объёмной сферой, при этом ночные огни и лава сохраняют выразительный контраст.
    float amb = uAmbient > 0.0001 ? clamp(uAmbient, 0.01, 0.65) : 0.18;
    float sysFill = 1.0 - lightMix;
    float hemi = geomN.y * 0.5 + 0.5;
    vec3 hemiTint = mix(vec3(0.64, 0.80, 1.08), vec3(0.88, 0.98, 1.20), hemi);
    vec3 ambient = hemiTint * amb;
    vec3 keyTint = length(uKeyLightColor) > 0.01 ? uKeyLightColor : vec3(1.0);
    vec3 color = albedo * (ambient + keyTint * 0.90 * term);
    color += albedo * vec3(0.16, 0.25, 0.38) * (0.36 + 0.64 * (1.0 - max(rawNdlGeom, 0.0))) * (0.34 + 0.44 * sysFill);
    color += mix(vec3(0.92, 0.96, 1.0), keyTint, 0.35) * specular * (1.0 - roughness * 0.50) * (0.25 + 0.75 * term);
    color += emission;
    if (uHasMask == 1) {
        // G: огни колонии горят строго на теневой стороне и только при uIsColonized == 1.
        if (uIsColonized == 1) {
            color += uColonyLightColor * packedMask.g * uEmissiveStrength * (1.75 * nightSide);
        }
        // B: природное свечение (лава / кислотные кальдеры) активно всегда, ярче на теневой стороне.
        color += uNaturalGlowColor * packedMask.b * uEmissiveStrength * (0.35 + 1.25 * nightSide);
    }
    // [V46/V65b] Мягкий атмосферный контур без пересвета на светлой кромке.
    float atmoSun = smoothstep(-0.24, 0.72, rawNdlGeom);
    color += uAtmosphere * rim * (0.06 + 0.42 * atmoSun + 0.20 * sysFill);
    // [V65b] Плавный shoulder-rolloff: ледяные/светлые миры не клипуют в плоский белый.
    vec3 over = max(color - vec3(0.72), vec3(0.0));
    color = min(color, vec3(0.72)) + over / (1.0 + over * 1.85);

    fragColor = vec4(color, 1.0);
}
"""

    const val CLOUD_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec2 vUv;

void main() {
    vNormal = mat3(uModel) * aNormal;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val CLOUD_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec2 vUv;

uniform sampler2D uCloudMap;
uniform vec3  uLightDir;
uniform float uOpacity;

out vec4 fragColor;

void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 1e-5 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    vec2 texUv = vec2(vUv.x, 1.0 - vUv.y);
    vec4 cloud = texture(uCloudMap, texUv);
    // [V70a-1] Android BitmapFactory декодирует RGBA WebP с premultiplied alpha:
    // снимаем двойное умножение на cloud.a при блендинге GL_SRC_ALPHA.
    vec3 baseRgb = cloud.a > 0.004 ? min(cloud.rgb / cloud.a, vec3(1.0)) : vec3(0.0);
    float rawNdl = dot(n, normalize(uLightDir + vec3(0.0001)));
    float term = smoothstep(-0.24, 0.72, rawNdl);
    vec3 col = baseRgb * (0.18 + 0.92 * term);
    fragColor = vec4(col, clamp(cloud.a * uOpacity, 0.0, 0.95));
}
"""

    const val ATMOSPHERE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    vNormal = mat3(uModel) * aNormal;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val ATMOSPHERE_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;

uniform vec3 uColor;
uniform vec3 uCameraPos;
uniform float uIntensity;
uniform vec3 uLightDir;
uniform int uHasLightDir;

out vec4 fragColor;

void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 1e-5 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    vec3 toCam = uCameraPos - vWorldPos;
    float camLen = length(toCam);
    vec3 viewDir = camLen > 1e-5 ? toCam / camLen : vec3(0.0, 0.0, 1.0);
    // [V46/V70a-1] Модуляция атмосферного ореола по освещённости: мягкий
    // читаемый Fresnel-лимб со стороны солнца и деликатный сумеречный контур
    // без возведения lightMod в квадрат и сжатия ореола в тонкую нитку.
    float lightMod = 1.0;
    if (uHasLightDir == 1) {
        float rawNdl = dot(n, normalize(uLightDir + vec3(0.0001)));
        lightMod = mix(0.18, 1.0, smoothstep(-0.28, 0.68, rawNdl));
    }
    float fresnel = pow(max(1.0 - abs(dot(n, viewDir)), 0.0001), 2.35);
    float alpha = clamp(fresnel * uIntensity * lightMod, 0.0, 0.88);
    fragColor = vec4(uColor * (0.85 + fresnel * 0.65), alpha);
}
"""

    // -------------------------------------------------------------------- star

    const val STAR_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vWorldPos;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    vNormal = mat3(uModel) * aNormal;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val STAR_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vWorldPos;

uniform float uTime;
uniform vec3 uCameraPos;
// [V26-04] Альфа звезды: на БАЗЕ сфера и корона гаснут до 0.
uniform float uAlpha;
// [V65b] Параметрические цвета звезды (`StarVisualProfile`, задел под V66).
uniform vec3 uCoreColor;
uniform vec3 uPlasmaColor;
uniform vec3 uCoronaColor;
// [V66c] Контрастность грануляции/пятен (M > 1.0, F < 1.0) и частота пульсации (PULSAR).
uniform float uGranulation;
uniform float uPulseSpeed;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.13, 0.41, 0.77));
    p *= 19.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash31(i), hash31(i + vec3(1,0,0)), f.x),
            mix(hash31(i + vec3(0,1,0)), hash31(i + vec3(1,1,0)), f.x), f.y),
        mix(mix(hash31(i + vec3(0,0,1)), hash31(i + vec3(1,0,1)), f.x),
            mix(hash31(i + vec3(0,1,1)), hash31(i + vec3(1,1,1)), f.x), f.y),
        f.z);
}

void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 1e-5 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    vec3 toCam = uCameraPos - vWorldPos;
    float camLen = length(toCam);
    vec3 viewDir = camLen > 1e-5 ? toCam / camLen : vec3(0.0, 0.0, 1.0);
    float ndv = clamp(dot(n, viewDir), 0.0, 1.0);
    float gran = uGranulation > 0.05 ? uGranulation : 1.0;
    float pSpeed = uPulseSpeed > 0.05 ? uPulseSpeed : 1.7;
    float turbulence = noise3(n * 7.0 + uTime * 0.35) * 0.5
        + noise3(n * 15.0 - uTime * 0.22) * 0.3;
    // [V66c] Контраст грануляции/пятен: для M усиливаем тёмные пятна, для F сглаживаем фотосферу.
    float spotNoise = clamp((turbulence - 0.38) * gran + 0.38, 0.04, 0.98);
    float pulse = 0.92 + 0.08 * sin(uTime * pSpeed);
    // [V65f/V67a] Плавный центрированный переход от раскалённого ядра к мягкой
    // кромке без резкого «обрезанного ножом» жёлтого круга в chase-камере.
    float centerGlow = smoothstep(0.12, 0.92, ndv);
    float limbDark = mix(0.68, 1.0, smoothstep(0.0, 0.55, ndv));
    float corona = pow(max(1.0 - ndv, 0.0001), 2.2) * smoothstep(0.0, 0.24, ndv);
    vec3 plasmaTint = length(uPlasmaColor) > 0.01 ? uPlasmaColor : vec3(1.0, 0.54, 0.14);
    vec3 coreTint   = length(uCoreColor)   > 0.01 ? uCoreColor   : vec3(1.0, 0.96, 0.84);
    vec3 rimTint    = length(uCoronaColor) > 0.01 ? uCoronaColor : vec3(1.0, 0.72, 0.26);
    vec3 plasma = mix(plasmaTint, coreTint, clamp(centerGlow * 0.56 + spotNoise * 0.44, 0.0, 1.0));
    vec3 color = plasma * (0.84 + spotNoise * 0.52) * pulse * limbDark;
    color = mix(rimTint * 0.95, color, smoothstep(0.0, 0.28, ndv));
    color += rimTint * corona * 0.76;
    // [V65h-1] Мягкий shoulder-rolloff: при близком зуме плазма и спектральный
    // класс звезды сохраняют фактуру и не выгорают в плоский белый диск.
    vec3 over = max(color - vec3(0.76), vec3(0.0));
    color = min(color, vec3(0.76)) + over / (1.0 + over * 2.2);
    float edgeAlpha = uAlpha * smoothstep(0.0, 0.20, ndv);
    fragColor = vec4(color, edgeAlpha);
}
"""

    // ------------------------------------------------------------ glow billboard

    const val GLOW_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;

uniform mat4 uViewProj;
uniform vec3 uCenter;
uniform vec3 uCameraRight;
uniform vec3 uCameraUp;
uniform float uSize;
uniform float uStretch;

out vec2 vLocal;

void main() {
    vec3 offset = uCameraRight * aPos.x * uSize
                + uCameraUp * aPos.y * uSize * uStretch;
    // Локальные координаты квада (±1) идут во фрагмент напрямую. Радиус
    // считается из них, а не из UV, поэтому ошибка в пересчёте UV не может
    // вернуть квадратную границу: на краю квада всегда r >= 1.0.
    vLocal = aPos.xy;
    gl_Position = uViewProj * vec4(uCenter + offset, 1.0);
}
"""

    const val GLOW_FRAG = """#version 300 es
precision highp float;

in vec2 vLocal;

uniform vec3 uColor;
uniform float uIntensity;
uniform float uFalloff;

out vec4 fragColor;

void main() {
    // [V65b/V65f] Плавное центрированное экспоненциальное затухание без резкого диска и жёсткой кромки.
    float r = length(vLocal);
    if (r >= 0.98) discard;
    float edge = 1.0 - smoothstep(0.55, 0.98, r);
    float expGlow = exp(-r * r * (2.4 + uFalloff * 2.6));
    float core = exp(-r * r * (7.2 + uFalloff * 5.0));
    float alpha = expGlow * uIntensity * edge;
    vec3 color = mix(uColor, vec3(1.0), core * 0.24) * (0.80 + core * 0.45);
    fragColor = vec4(color * expGlow * edge, alpha * edge);
}
"""

    // --------------------------------------------------- pulsar polar jets (V66c)

    /**
     * [V66c] Мягкие полупрозрачные конусы полярных джетов нейтронной звезды (PULSAR).
     * Рендерится с `WARP_VERT` вдоль полярной оси (перпендикулярно плоскости орбит,
     * наклон <= 6°), аддитивный блендинг, FP16-безопасный для Adreno / Galaxy S23.
     */
    const val PULSAR_JET_FRAG = """#version 300 es
precision highp float;

in vec2 vLocal;

uniform vec3 uCoreColor;
uniform vec3 uOuterColor;
uniform float uAlpha;
uniform float uTime;

out vec4 fragColor;

void main() {
    float along = abs(vLocal.y);
    if (along >= 0.99) discard;
    float coneW = mix(0.08, 0.92, along);
    float u = abs(vLocal.x) / max(coneW, 0.02);
    if (u >= 1.0) discard;
    float radialSoft = exp(-u * u * 2.6) * (1.0 - smoothstep(0.58, 1.0, u));
    float coreBeam = exp(-u * u * 10.5) * (1.0 - smoothstep(0.42, 0.90, u));
    float startFade = smoothstep(0.02, 0.12, along);
    float tipFade = exp(-along * 1.45) * (1.0 - smoothstep(0.66, 0.99, along));
    float polarBase = exp(-along * along * 28.0) * exp(-u * u * 3.5) * 0.55;
    float stream = 0.86 + 0.14 * sin(along * 14.0 - uTime * 7.5);
    float pulse = 0.88 + 0.12 * sin(uTime * 5.8);
    float beamMask = ((radialSoft * 0.72 + coreBeam * 1.05) * startFade * tipFade + polarBase) * stream * pulse;
    float alpha = clamp(beamMask * uAlpha, 0.0, 0.92);
    if (alpha < 0.004) discard;
    vec3 col = mix(uOuterColor, uCoreColor, clamp(coreBeam * 0.85 + (1.0 - along) * 0.30, 0.0, 1.0));
    // [V67a] Без двойного умножения на alpha (блендинг GL_SRC_ALPHA, GL_ONE уже умножает rgb на alpha).
    fragColor = vec4(col * (0.95 + coreBeam * 0.65), alpha);
}
"""

    // ------------------------------------------- holo anomaly marker (billboard)

    const val HOLO_FRAG = """#version 300 es
precision highp float;

in vec2 vLocal;

uniform vec3  uColor;
uniform vec3  uAccent;
uniform float uIntensity;
uniform float uTime;
uniform float uHostile;

out vec4 fragColor;

void main() {
    // Круглый тактический маркер без квадратной границы: только тонкие
    // голографические контуры ромба и прицела, край квада отброшен.
    float r = length(vLocal);
    if (r >= 0.94) discard;
    vec2 p = vLocal;
    float diamond = abs(p.x) + abs(p.y);
    float outline = 1.0 - smoothstep(0.015, 0.045, abs(diamond - 0.58));
    float inner = (1.0 - smoothstep(0.010, 0.030, abs(diamond - 0.36))) * 0.55;
    float crossX = (1.0 - smoothstep(0.008, 0.024, abs(p.y))) * step(abs(p.x), 0.24) * 0.55;
    float crossY = (1.0 - smoothstep(0.008, 0.024, abs(p.x))) * step(abs(p.y), 0.24) * 0.55;
    float dotCore = 1.0 - smoothstep(0.030, 0.070, r);
    float pulse = 0.82 + 0.18 * sin(uTime * 2.4 + uHostile * 2.1);
    float glow = pow(clamp(1.0 - r, 0.0, 1.0), 2.4) * 0.24;
    float line = outline + inner + crossX + crossY;
    float alpha = (line * 0.95 + dotCore * 0.90 + glow) * pulse * uIntensity;
    vec3 color = uColor * (outline + crossX + crossY + glow * 1.3)
        + uAccent * (inner * 0.7 + dotCore * 1.15)
        + mix(uColor, uAccent, uHostile) * (0.20 * dotCore);
    float edge = 1.0 - smoothstep(0.82, 0.94, r);
    fragColor = vec4(color * edge, alpha * edge);
}
"""

    // -------------------------------------------------- faction warp effects

    /**
     * Квад варп-эффекта: `aPos` ∈ [-1, 1], локальные координаты идут прямо во
     * фрагментный шейдер. Базис (`uAxisX`, `uAxisY`) задаёт рендерер: билборд
     * камеры, плоскость колец вокруг оси прыжка или растяжение вдоль курса.
     */
    const val WARP_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;

uniform mat4 uViewProj;
uniform vec3 uCenter;
uniform vec3 uAxisX;
uniform vec3 uAxisY;
uniform float uSizeX;
uniform float uSizeY;

out vec2 vLocal;

void main() {
    vLocal = aPos.xy;
    vec3 offset = uAxisX * (aPos.x * uSizeX) + uAxisY * (aPos.y * uSizeY);
    gl_Position = uViewProj * vec4(uCenter + offset, 1.0);
}
"""

    const val WARP_FRAG = """#version 300 es
precision highp float;

in vec2 vLocal;

uniform int   uKind;    // 0 AEGIS, 1 VESPERA, 2 XYLAR
uniform int   uMode;    // 0 = карточка колец/разлома, 1 = продольный импульс AEGIS
uniform float uPhase;   // 0..1 жизнь эффекта
uniform float uAlpha;   // общий конверт затухания * baseBlend
uniform float uTime;
uniform vec3  uColorA;  // яркое ядро
uniform vec3  uColorB;  // цветовой акцент фракции

out vec4 fragColor;

void main() {
    // Край квада гасится в ноль ДО его границы (|x| или |y| > 0.98), поэтому
    // аддитивное свечение никогда не даёт квадратной рамки.
    float box = max(abs(vLocal.x), abs(vLocal.y));
    float edge = 1.0 - smoothstep(0.80, 0.98, box);
    float r = length(vLocal);
    vec3 color = vec3(0.0);
    float alpha = 0.0;

    if (uKind == 0 && uMode == 1) {
        // AEGIS: холодный цианово-белый импульс, вытянутый по вектору полёта.
        float ax = abs(vLocal.x);
        float ay = abs(vLocal.y);
        float core = exp(-ay * 2.2) * exp(-ax * 9.0);
        float halo = exp(-ay * 1.1) * pow(max(0.0, 1.0 - ax), 2.0);
        float tail = smoothstep(0.0, 0.75, max(0.0, -vLocal.y)) * exp(-ax * 3.2);
        float pulse = 0.85 + 0.15 * sin(uTime * 26.0);
        color = uColorA * (core * 2.6 + halo * 0.55 + tail * 0.35) * pulse
              + uColorB * (halo * 0.5 + tail * 0.3);
        alpha = (core * 1.1 + halo * 0.45 + tail * 0.22) * edge;
    } else if (uKind == 0) {
        // AEGIS: тонкое радиальное ударное кольцо и вспышка ядра.
        float ringR = mix(0.10, 0.82, uPhase);
        float width = 0.035 + 0.030 * (1.0 - uPhase);
        float ring = 1.0 - smoothstep(0.0, width, abs(r - ringR));
        float burst = pow(max(0.0, 1.0 - r / 0.42), 3.0) * (1.0 - uPhase);
        color = uColorA * (ring * 1.9 + burst * 1.5) + uColorB * ring * 0.5;
        alpha = (ring * 0.85 + burst * 0.90) * edge;
    } else if (uKind == 1) {
        // VESPERA: золотисто-янтарные кольца, плавно расходящиеся по оси прыжка.
        float glow = pow(max(0.0, 1.0 - r / 0.46), 3.2) * (0.82 + 0.18 * sin(uTime * 6.0));
        color += uColorA * glow * 1.5;
        alpha += glow * 0.95;
        for (int i = 0; i < 3; i++) {
            float k = fract(uPhase * 0.9 + float(i) / 3.0);
            float rr = mix(0.16, 0.86, k);
            float w = 0.030 + 0.035 * (1.0 - k);
            float ring = 1.0 - smoothstep(0.0, w, abs(r - rr));
            float fade = smoothstep(0.0, 0.10, k) * (1.0 - k);
            color += uColorA * ring * fade * (1.4 + k * 0.8);
            alpha += ring * fade * 0.85;
        }
        color *= edge;
        alpha *= edge;
    } else {
        // XYLAR: органический био-разлом — неровный процедурный край и
        // пульсирующее изумрудно-бирюзовое ядро.
        float ang = atan(vLocal.y, vLocal.x);
        float wob = 0.60
            + 0.12 * sin(ang * 5.0 + uTime * 2.2)
            + 0.07 * sin(ang * 9.0 - uTime * 1.7)
            + 0.05 * sin(ang * 17.0 + 3.7 + uTime * 0.9);
        float pulse = 0.82 + 0.18 * sin(uTime * 4.4);
        float inside = 1.0 - smoothstep(wob - 0.10, wob + 0.02, r);
        float torn = 1.0 - smoothstep(0.0, 0.075, abs(r - wob));
        float veins = pow(abs(sin(ang * 7.0 + r * 9.0 - uTime * 2.6)), 14.0) * inside;
        float core = pow(max(0.0, 1.0 - r / max(wob * 0.92, 0.05)), 2.2) * pulse;
        color = uColorB * core * 1.8 + uColorA * (torn * 1.7 + veins * 0.9) * pulse;
        alpha = (core * 0.95 + torn * 0.80 + veins * 0.30) * pulse * edge;
        color *= edge;
    }

    fragColor = vec4(color * uAlpha, clamp(alpha * uAlpha, 0.0, 1.0));
}
"""

    // -------------------------------------------------------------------- ship

    const val SHIP_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vWorldPos;
out vec2 vUv;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    // Нормаль в мировое пространство и сразу нормализуем: модельная матрица
    // корабля — это поворот с равномерным масштабом, поэтому mat3(uModel)
    // эквивалентна нормальной матрице (обратное транспонирование не нужно).
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val SHIP_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vWorldPos;
in vec2 vUv;

uniform vec3  uColor;          // hull tint, used by the procedural meshes
uniform vec3  uAccent;         // faction accent
uniform vec3  uLightDir;       // world-space direction to the key light (the star)
uniform vec3  uCameraPos;
uniform float uGlow;
uniform float uEmissive;
uniform int   uHasTexture;     // 1 = draw the baked model maps
uniform float uEmissiveBoost;  // additive engine/running-light strength
uniform float uMatte;          // [V50] 1 = matte patrol hull, no hot spec/rim
uniform sampler2D uDiffuse;
uniform sampler2D uEmissiveMap;

out vec4 fragColor;

// Мягкая полусферическая подсветка: холодный «верх» (свет звёзд/туманности)
// и тёмно-стальной «низ». Теневая сторона корпуса остаётся читаемой, но не
// выглядит залитой светом.
const vec3 AMBIENT_SKY    = vec3(0.24, 0.31, 0.44);
const vec3 AMBIENT_GROUND = vec3(0.11, 0.15, 0.22);
const vec3 RIM_TINT       = vec3(0.45, 0.72, 1.00);

void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 1e-5 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    // Двусторонняя нормаль: у корабля есть отзеркаленные панели (CW-обход),
    // и изнанка обшивки не должна выглядеть чёрной дырой.
    if (!gl_FrontFacing) n = -n;
    vec3 viewDir = normalize(uCameraPos - vWorldPos);
    vec3 lightDir = normalize(uLightDir);

    // Половина Ламберта: терминатор мягкий, теневая сторона не проваливается
    // в чистый чёрный даже на фоне яркой звезды.
    float ndl = dot(n, lightDir) * 0.5 + 0.5;
    float diffuse = ndl * ndl;
    float hemi = n.y * 0.5 + 0.5;
    vec3 ambient = mix(AMBIENT_GROUND, AMBIENT_SKY, hemi);

    // Умеренный блик: только на освещённой стороне и с малой силой, чтобы на
    // корпусе не появлялись выжженные белые пятна.
    vec3 halfDir = normalize(lightDir + viewDir);
    float matte = clamp(uMatte, 0.0, 1.0);
    float spec = pow(max(dot(n, halfDir), 0.0), 44.0) * 0.22 * smoothstep(0.45, 1.0, ndl);
    spec *= mix(1.0, 0.10, matte);

    // Мягкий контровой свет по касательной к силуэту — отделяет корабль от
    // чёрного космоса холодным кантом.
    float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 2.3);
    vec3 rimLight = RIM_TINT * rim * (0.20 + 0.40 * (1.0 - diffuse)) * mix(1.0, 0.35, matte);

    vec3 albedo;
    if (uHasTexture == 1) {
        albedo = texture(uDiffuse, vUv).rgb;
    } else {
        albedo = uColor;
    }

    vec3 color = albedo * (ambient * mix(1.0, 0.82, matte) + 0.9 * diffuse * mix(1.0, 0.78, matte)) + vec3(spec) + rimLight;
    if (uHasTexture == 1) {
        // Additive engine glow: the emissive map only covers thruster bells and
        // running lights, so adding it reads as light instead of paint.
        // [V20-09] Ореол вокруг ярких участков карты: свет сопла не обрывается
        // на границе текстуры и корабль в полёте читается на фоне космоса.
        vec3 emissive = texture(uEmissiveMap, vUv).rgb;
        color += emissive * uEmissiveBoost;
        color += emissive * emissive * uEmissiveBoost * 0.55;
    } else {
        color += uAccent * (uGlow + uEmissive) * mix(1.0, 0.20, matte);
    }
    // Мягкий срез вместо жёсткого клиппинга в белый: плоские кормовые плиты
    // атласа давали ровное белое пятно с резкими краями вокруг сопла.
    // До 0.8 цвет не меняется, выше — плавно поджимается, поэтому блики
    // сохраняют детали вместо заливки в чистый белый.
    // [V50] Матовый патруль держим ниже порога выбеливания.
    float cap = mix(0.80, 0.56, matte);
    vec3 over = max(color - vec3(cap), vec3(0.0));
    color = min(color, vec3(cap)) + over / (1.0 + over * 4.0);
    fragColor = vec4(color, 1.0);
}
"""

    // -------------------------------------------------------------------- beam

    const val BEAM_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;

out vec2 vUv;

void main() {
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val BEAM_FRAG = """#version 300 es
precision highp float;

in vec2 vUv;

uniform vec3 uColor;
uniform float uIntensity;
uniform float uTime;

out vec4 fragColor;

void main() {
    float across = abs(vUv.x * 2.0 - 1.0);
    // Радиальное затухание: `edge` доходит до нуля на краю квада, поэтому
    // граница факела никогда не даёт квадратного или пиксельного следа.
    float edge = pow(clamp(1.0 - across, 0.0, 1.0), 1.5);
    float core = pow(clamp(1.0 - across, 0.0, 1.0), 7.0);
    // [V20-09] Широкий ионный ореол вокруг ядра: шлейф читается на фоне
    // космоса, а у кормы остаётся мягкий, а не выжженный край.
    float halo = pow(clamp(1.0 - across, 0.0, 1.0), 2.2);
    // Плавное затухание вдоль факела: без него у шлейфа видны торцы-прямоугольники.
    float along = smoothstep(0.0, 0.12, vUv.y) * smoothstep(1.0, 0.45, vUv.y);
    float flicker = 0.88 + 0.12 * sin(uTime * 43.0 + vUv.y * 18.0);
    vec3 color = uColor * (0.60 + core * 3.0 + halo * 0.55) * flicker * along;
    float alpha = edge * along * uIntensity;
    fragColor = vec4(color, alpha);
}
"""

    // ------------------------------------------------------------------ shield

    const val SHIELD_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vWorldPos;
out vec2 vUv;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    vNormal = mat3(uModel) * aNormal;
    vUv = vec2(atan(aNormal.z, aNormal.x) / 6.2831853 + 0.5,
               asin(clamp(aNormal.y, -1.0, 1.0)) / 3.1415926 + 0.5);
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val SHIELD_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vWorldPos;
in vec2 vUv;

uniform vec3 uColor;
uniform vec3 uCameraPos;
uniform float uIntensity;
uniform float uTime;
uniform float uRemaining;   // 0..1 shield remaining

out vec4 fragColor;

vec2 hexCoord(vec2 uv) {
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(uv, r) - h;
    vec2 b = mod(uv - h, r) - h;
    return dot(a, a) < dot(b, b) ? a : b;
}

float hexGrid(vec2 uv) {
    vec2 h = hexCoord(uv);
    float d = max(abs(h.x), abs(h.y) * 0.5 + abs(h.x) * 0.8660254);
    return smoothstep(0.38, 0.48, d);
}

void main() {
    float nLen = length(vNormal);
    vec3 n = nLen > 1e-5 ? vNormal / nLen : vec3(0.0, 1.0, 0.0);
    vec3 viewDir = normalize(uCameraPos - vWorldPos);
    float fresnel = pow(1.0 - abs(dot(n, viewDir)), 2.0);

    vec2 gridUv = vec2(vUv.x * 22.0, vUv.y * 13.0);
    float hex = hexGrid(gridUv);
    float sweep = 0.5 + 0.5 * sin(uTime * 7.0 - vUv.y * 14.0);
    float pulse = 0.7 + 0.3 * sin(uTime * 15.0);

    float alpha = (0.02 + fresnel * 0.28 + hex * 0.12 * (0.5 + uRemaining)) * uIntensity * pulse;
    vec3 color = mix(uColor, vec3(1.0), fresnel * 0.45) * (0.55 + fresnel * 1.6 + sweep * 0.2);
    fragColor = vec4(color, alpha);
}
"""

    // -------------------------------------------------------------------- ring

    const val RING_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec2 vUv;

void main() {
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val RING_FRAG = """#version 300 es
precision highp float;

in vec2 vUv;

uniform vec3 uColor;
uniform float uAlpha;
uniform float uDash;      // 0 = continuous, >0 = number of dashes

out vec4 fragColor;

void main() {
    if (uDash > 0.5) {
        float mask = step(0.48, fract(vUv.y * uDash));
        fragColor = vec4(uColor, uAlpha * mask);
        return;
    }
    // [V50/V65b] Сплошная голографическая циановая дуга орбиты: чёткое ядро и деликатный ореол.
    float across = abs(vUv.x * 2.0 - 1.0);
    float core = 1.0 - smoothstep(0.0, 0.44, across);
    float halo = 1.0 - smoothstep(0.0, 1.0, across);
    float alpha = uAlpha * (core * 0.94 + halo * 0.40);
    vec3 color = uColor * (1.05 + core * 1.35);
    fragColor = vec4(color, alpha);
}
"""

    // --------------------------------------------------------------- starfield

    const val STARFIELD_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;   // unused, attribute only

uniform float uTime;
uniform float uScale;

out float vTwinkle;

void main() {
    gl_Position = vec4(aPos.xy, 0.999, 1.0);
    gl_PointSize = clamp(aNormal.x * uScale, 1.0, 6.0);
    vTwinkle = 0.55 + 0.45 * sin(uTime * 1.3 + aNormal.x * 37.0);
}
"""

    const val STARFIELD_FRAG = """#version 300 es
precision highp float;

in float vTwinkle;
out vec4 fragColor;

void main() {
    vec2 d = gl_PointCoord * 2.0 - 1.0;
    float a = smoothstep(1.0, 0.0, length(d));
    fragColor = vec4(vec3(0.72, 0.84, 1.0), a * 0.55 * vTwinkle);
}
"""

    // --------------------------------------------------------- 3D bridge cockpit

    const val COCKPIT_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormal;
out vec3 vLocalPos;
out vec3 vViewPos;
out vec2 vUv;

void main() {
    vec4 viewPos = uModel * vec4(aPos, 1.0);
    vViewPos = viewPos.xyz;
    vLocalPos = aPos;
    vNormal = mat3(uModel) * aNormal;
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val COCKPIT_FRAG = """#version 300 es
precision highp float;

in vec3 vNormal;
in vec3 vLocalPos;
in vec3 vViewPos;
in vec2 vUv;

uniform vec3  uAccent;
uniform float uTime;
uniform int   uKind; // 0 = armored canopy struts/hull, 1 = holographic console

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    vec3 n = normalize(vNormal);
    vec3 viewDir = normalize(-vViewPos);
    vec3 keyLight = normalize(vec3(0.35, 0.82, 0.45));
    float ndl = max(dot(n, keyLight), 0.0);
    vec3 halfVec = normalize(keyLight + viewDir);
    float spec = pow(max(dot(n, halfVec), 0.0), 36.0);
    float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 2.5);

    if (uKind == 1) {
        // Holographic command console surface with grid, scanlines & active telemetry bars.
        vec2 grid = abs(fract(vUv * vec2(12.0, 6.0)) - 0.5);
        float gridLine = 1.0 - smoothstep(0.42, 0.48, max(grid.x, grid.y));
        float scan = 0.65 + 0.35 * sin(vUv.y * 72.0 - uTime * 3.5);
        float pulse = 0.85 + 0.15 * sin(uTime * 2.2 + vUv.x * 6.283);
        float radarRing = 1.0 - smoothstep(0.015, 0.045, abs(length(vUv - vec2(0.5, 0.5)) - 0.32));
        float bezel = step(0.05, vUv.x) * step(vUv.x, 0.95) * step(0.08, vUv.y) * step(vUv.y, 0.92);

        vec3 baseMetal = vec3(0.03, 0.045, 0.07);
        vec3 holoGlow = uAccent * ((0.22 + 0.45 * (1.0 - gridLine) + 0.55 * radarRing) * scan * pulse) * bezel;
        vec3 borderEdge = uAccent * (1.0 - bezel) * 0.42;
        vec3 col = baseMetal * (0.4 + 0.6 * ndl) + holoGlow + borderEdge + vec3(0.25) * spec;
        fragColor = vec4(col, 0.94);
    } else {
        // Procedural brushed armor plating, panel seams, corner rivets & console bounce light.
        vec2 cell = fract(vUv * vec2(4.0, 6.0));
        vec2 cellId = floor(vUv * vec2(4.0, 6.0));
        float seamX = smoothstep(0.0, 0.05, cell.x) * smoothstep(1.0, 0.95, cell.x);
        float seamY = smoothstep(0.0, 0.04, cell.y) * smoothstep(1.0, 0.96, cell.y);
        float seam = seamX * seamY;

        float grain = hash21(floor(vUv * vec2(96.0, 144.0))) * 0.035;
        float shadeVar = hash21(cellId) * 0.05;
        vec3 plateBase = vec3(0.08, 0.10, 0.13) + vec3(grain + shadeVar);
        vec3 recessedSeam = vec3(0.025, 0.03, 0.04);
        vec3 metal = mix(recessedSeam, plateBase, seam);

        // Specular highlight along beveled armor ribs + subtle upward bounce from console.
        float consoleBounce = smoothstep(0.3, -0.5, vLocalPos.y) * 0.18;
        vec3 color = metal * (0.28 + 0.72 * ndl)
            + vec3(0.55, 0.65, 0.78) * spec * 0.42 * seam
            + uAccent * (rim * 0.22 + consoleBounce);
        fragColor = vec4(color, 1.0);
    }
}
"""
}
