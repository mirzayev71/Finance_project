/**
 * Finance.yeta.uz — Vibrant Studio 3D WebGL Engine (Three.js)
 * Rich colorful glossy 3D models (holographic metallic card, 24K gold coins,
 * iridescent liquid-chrome ribbons, neon orbital rings, emerald/sapphire gems)
 * engineered to shine vividly through colorless iPhone Liquid Glass UI cards
 * at smooth 60fps on mobile and desktop.
 */
(function (global) {
  'use strict';

  const Finance3D = {
    _instances: [],
    _theme: 'dark'
  };

  function isReducedMotion() {
    return window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  function isMobileDevice() {
    return window.innerWidth < 768 || (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4);
  }

  /**
   * Procedural colorful iridescent studio environment map (Apple / Stripe style).
   * Gives every glossy 3D surface rich sapphire, violet, emerald, and gold reflections.
   */
  function createColorfulStudioEnv(renderer, isDark) {
    try {
      const c = document.createElement('canvas');
      c.width = 256;
      c.height = 128;
      const ctx = c.getContext('2d');

      const bg = ctx.createLinearGradient(0, 0, 256, 128);
      if (isDark) {
        bg.addColorStop(0, '#0f172a');
        bg.addColorStop(0.35, '#1e1b4b');
        bg.addColorStop(0.7, '#064e3b');
        bg.addColorStop(1, '#0c4a6e');
      } else {
        bg.addColorStop(0, '#dbeafe');
        bg.addColorStop(0.35, '#ede9fe');
        bg.addColorStop(0.7, '#d1fae5');
        bg.addColorStop(1, '#fef3c7');
      }
      ctx.fillStyle = bg;
      ctx.fillRect(0, 0, 256, 128);

      // Studio softbox highlights (white + cyan + violet + warm gold)
      const lights = [
        [45, 22, 48, 'rgba(255, 255, 255, 0.95)'],
        [185, 28, 52, 'rgba(56, 189, 248, 0.92)'],
        [120, 96, 56, 'rgba(167, 139, 250, 0.88)'],
        [220, 92, 46, 'rgba(251, 191, 36, 0.88)'],
        [28, 98, 44, 'rgba(52, 211, 153, 0.85)']
      ];
      lights.forEach(([x, y, r, col]) => {
        const g = ctx.createRadialGradient(x, y, 2, x, y, r);
        g.addColorStop(0, col);
        g.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = g;
        ctx.fillRect(x - r, y - r, r * 2, r * 2);
      });

      const tex = new THREE.CanvasTexture(c);
      tex.mapping = THREE.EquirectangularReflectionMapping;
      if (THREE.sRGBEncoding) tex.encoding = THREE.sRGBEncoding;

      if (typeof THREE.PMREMGenerator === 'function') {
        const pmrem = new THREE.PMREMGenerator(renderer);
        pmrem.compileEquirectangularShader();
        const envRT = pmrem.fromEquirectangular(tex);
        tex.dispose();
        pmrem.dispose();
        return envRT.texture;
      }
      return tex;
    } catch (e) {
      return null;
    }
  }

  function createRoundedRectShape(w, h, r) {
    const s = new THREE.Shape();
    const x = -w / 2;
    const y = -h / 2;
    s.moveTo(x + r, y);
    s.lineTo(x + w - r, y);
    s.quadraticCurveTo(x + w, y, x + w, y + r);
    s.lineTo(x + w, y + h - r);
    s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
    s.lineTo(x + r, y + h);
    s.quadraticCurveTo(x, y + h, x, y + h - r);
    s.lineTo(x, y + r);
    s.quadraticCurveTo(x, y, x + r, y);
    return s;
  }

  /**
   * Rich Holographic Metallic Bank Card Texture (Deep Royal Sapphire / Emerald + 24K Gold Chip)
   */
  function createRichCardTexture(accent) {
    const c = document.createElement('canvas');
    c.width = 512;
    c.height = 320;
    const ctx = c.getContext('2d');

    const grad = ctx.createLinearGradient(0, 0, 512, 320);
    if (accent === 'emerald') {
      grad.addColorStop(0, '#022c22');
      grad.addColorStop(0.38, '#047857');
      grad.addColorStop(0.75, '#0ea5e9');
      grad.addColorStop(1, '#312e81');
    } else {
      grad.addColorStop(0, '#0b1120');
      grad.addColorStop(0.35, '#1d4ed8');
      grad.addColorStop(0.72, '#6d28d9');
      grad.addColorStop(1, '#0284c7');
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 512, 320);

    // Vivid holographic aurora blooms inside card
    const b1 = ctx.createRadialGradient(420, 55, 10, 420, 55, 220);
    b1.addColorStop(0, 'rgba(56, 189, 248, 0.72)');
    b1.addColorStop(1, 'rgba(56, 189, 248, 0)');
    ctx.fillStyle = b1;
    ctx.fillRect(0, 0, 512, 320);

    const b2 = ctx.createRadialGradient(85, 285, 10, 85, 285, 210);
    b2.addColorStop(0, accent === 'emerald' ? 'rgba(52, 211, 153, 0.7)' : 'rgba(236, 72, 153, 0.45)');
    b2.addColorStop(1, 'rgba(0, 0, 0, 0)');
    ctx.fillStyle = b2;
    ctx.fillRect(0, 0, 512, 320);

    // Fine geometric orbital waves
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.14)';
    ctx.lineWidth = 1.5;
    for (let i = 0; i < 6; i++) {
      ctx.beginPath();
      ctx.arc(445, 265, 65 + i * 28, Math.PI, Math.PI * 1.65);
      ctx.stroke();
    }

    // Crisp luminous inner frame
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.35)';
    ctx.lineWidth = 3;
    ctx.strokeRect(3, 3, 506, 314);

    // 24K Gold EMV Chip
    const chipGrad = ctx.createLinearGradient(42, 106, 110, 156);
    chipGrad.addColorStop(0, '#fef08a');
    chipGrad.addColorStop(0.45, '#f59e0b');
    chipGrad.addColorStop(1, '#b45309');
    ctx.fillStyle = chipGrad;
    ctx.beginPath();
    if (typeof ctx.roundRect === 'function') ctx.roundRect(42, 106, 68, 48, 9);
    else ctx.rect(42, 106, 68, 48);
    ctx.fill();
    ctx.strokeStyle = 'rgba(120, 53, 15, 0.5)';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(42, 122); ctx.lineTo(110, 122);
    ctx.moveTo(42, 138); ctx.lineTo(110, 138);
    ctx.moveTo(64, 106); ctx.lineTo(64, 154);
    ctx.moveTo(88, 106); ctx.lineTo(88, 154);
    ctx.stroke();

    // Brand typography
    ctx.fillStyle = '#ffffff';
    ctx.font = '800 25px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('FINANCE', 42, 62);
    ctx.fillStyle = '#bae6fd';
    ctx.font = '700 13px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('YETA.UZ • PRO', 166, 60);

    // Contactless icon
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.85)';
    ctx.lineWidth = 2.6;
    for (let r = 8; r <= 20; r += 6) {
      ctx.beginPath();
      ctx.arc(448, 56, r, -0.65, 0.65);
      ctx.stroke();
    }

    // Card digits
    ctx.fillStyle = 'rgba(255, 255, 255, 0.96)';
    ctx.font = '700 22px ui-monospace, SFMono-Regular, monospace';
    ctx.fillText('••••  ••••  ••••  2026', 42, 212);

    // Footer metadata
    ctx.fillStyle = 'rgba(226, 232, 240, 0.75)';
    ctx.font = '600 11px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('SMART WEALTH', 42, 254);
    ctx.fillText('MULTI-CURRENCY', 325, 254);
    ctx.fillStyle = '#ffffff';
    ctx.font = '700 16px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('UZS • USD • AI', 42, 278);

    // Vibrant Mastercard-style dual glowing circles
    ctx.fillStyle = 'rgba(245, 158, 11, 0.92)';
    ctx.beginPath(); ctx.arc(430, 268, 16, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = 'rgba(56, 189, 248, 0.88)';
    ctx.beginPath(); ctx.arc(450, 268, 16, 0, Math.PI * 2); ctx.fill();

    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 4;
    if (THREE.sRGBEncoding) tex.encoding = THREE.sRGBEncoding;
    return tex;
  }

  function createCoinTexture(symbol, c1, c2, c3, inkColor) {
    const c = document.createElement('canvas');
    c.width = 256;
    c.height = 256;
    const ctx = c.getContext('2d');

    const grad = ctx.createRadialGradient(92, 84, 14, 128, 128, 134);
    grad.addColorStop(0, c1);
    grad.addColorStop(0.6, c2);
    grad.addColorStop(1, c3);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 256, 256);

    ctx.strokeStyle = 'rgba(255, 255, 255, 0.72)';
    ctx.lineWidth = 9;
    ctx.beginPath(); ctx.arc(128, 128, 102, 0, Math.PI * 2); ctx.stroke();

    ctx.strokeStyle = 'rgba(0, 0, 0, 0.2)';
    ctx.lineWidth = 3;
    ctx.beginPath(); ctx.arc(128, 128, 88, 0, Math.PI * 2); ctx.stroke();

    ctx.fillStyle = inkColor || '#78350f';
    ctx.font = '800 96px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(symbol, 131, 135);

    ctx.fillStyle = '#ffffff';
    ctx.fillText(symbol, 127, 131);

    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 2;
    if (THREE.sRGBEncoding) tex.encoding = THREE.sRGBEncoding;
    return tex;
  }

  function createSoftGlowDot() {
    const c = document.createElement('canvas');
    c.width = 64;
    c.height = 64;
    const ctx = c.getContext('2d');
    const g = ctx.createRadialGradient(32, 32, 1, 32, 32, 30);
    g.addColorStop(0, 'rgba(255, 255, 255, 1)');
    g.addColorStop(0.35, 'rgba(125, 211, 252, 0.8)');
    g.addColorStop(1, 'rgba(59, 130, 246, 0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 64, 64);
    return new THREE.CanvasTexture(c);
  }

  function buildRichBankCard(envMap, accent) {
    const group = new THREE.Group();
    const w = 3.15, h = 1.98, r = 0.2;
    const shape = createRoundedRectShape(w, h, r);
    const extrudeGeom = new THREE.ExtrudeGeometry(shape, {
      depth: 0.09,
      bevelEnabled: true,
      bevelThickness: 0.028,
      bevelSize: 0.028,
      bevelSegments: 4
    });
    extrudeGeom.center();

    const edgeMat = new THREE.MeshPhysicalMaterial({
      color: accent === 'emerald' ? 0x34d399 : 0x60a5fa,
      emissive: accent === 'emerald' ? 0x059669 : 0x1d4ed8,
      emissiveIntensity: 0.28,
      metalness: 0.85,
      roughness: 0.16,
      clearcoat: 1.0,
      envMap: envMap || null,
      envMapIntensity: 1.5
    });
    group.add(new THREE.Mesh(extrudeGeom, edgeMat));

    const cardTex = createRichCardTexture(accent);
    const faceMat = new THREE.MeshPhysicalMaterial({
      map: cardTex,
      metalness: 0.25,
      roughness: 0.2,
      clearcoat: 0.9,
      clearcoatRoughness: 0.1,
      envMap: envMap || null,
      envMapIntensity: 1.15
    });

    const faceGeom = new THREE.ShapeGeometry(shape);
    const pos = faceGeom.attributes.position;
    const uvs = new Float32Array(pos.count * 2);
    for (let i = 0; i < pos.count; i++) {
      uvs[i * 2] = (pos.getX(i) + w / 2) / w;
      uvs[i * 2 + 1] = (pos.getY(i) + h / 2) / h;
    }
    faceGeom.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));

    const frontFace = new THREE.Mesh(faceGeom, faceMat);
    frontFace.position.z = 0.076;
    group.add(frontFace);

    const backFace = new THREE.Mesh(faceGeom, faceMat);
    backFace.rotation.y = Math.PI;
    backFace.position.z = -0.076;
    group.add(backFace);

    group.userData.mats = [edgeMat, faceMat];
    return group;
  }

  function buildGlossyCoin(radius, thickness, symbol, c1, c2, c3, rimHex, envMap) {
    const tex = createCoinTexture(symbol, c1, c2, c3);
    const rimMat = new THREE.MeshPhysicalMaterial({
      color: rimHex,
      emissive: rimHex,
      emissiveIntensity: 0.16,
      metalness: 0.9,
      roughness: 0.15,
      clearcoat: 1.0,
      envMap: envMap || null,
      envMapIntensity: 1.6
    });
    const capMat = new THREE.MeshPhysicalMaterial({
      map: tex,
      metalness: 0.55,
      roughness: 0.18,
      clearcoat: 0.85,
      envMap: envMap || null,
      envMapIntensity: 1.35
    });
    const coin = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius, thickness, 36), [rimMat, capMat, capMat]);
    coin.rotation.x = Math.PI / 2;
    coin.userData.mats = [rimMat, capMat];
    return coin;
  }

  function makeGlossyMat(colorHex, emissiveHex, envMap, opts) {
    const o = opts || {};
    return new THREE.MeshPhysicalMaterial({
      color: colorHex,
      emissive: emissiveHex || colorHex,
      emissiveIntensity: o.emissiveIntensity !== undefined ? o.emissiveIntensity : 0.25,
      metalness: o.metalness !== undefined ? o.metalness : 0.48,
      roughness: o.roughness !== undefined ? o.roughness : 0.12,
      clearcoat: 1.0,
      clearcoatRoughness: 0.06,
      envMap: envMap || null,
      envMapIntensity: o.envIntensity || 1.75,
      transparent: !!o.transparent,
      opacity: o.opacity !== undefined ? o.opacity : 1.0
    });
  }

  function createSafeRenderer(canvas, mobile) {
    try {
      const renderer = new THREE.WebGLRenderer({
        canvas: canvas,
        antialias: true, // Always crisp edges on mobile & desktop!
        alpha: true,
        powerPreference: mobile ? 'default' : 'high-performance'
      });
      const maxDpr = mobile ? 1.45 : 1.75;
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr));
      if ('outputColorSpace' in renderer && THREE.SRGBColorSpace) {
        renderer.outputColorSpace = THREE.SRGBColorSpace;
      } else if ('outputEncoding' in renderer && THREE.sRGBEncoding) {
        renderer.outputEncoding = THREE.sRGBEncoding;
      }
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.08;
      return renderer;
    } catch (e) {
      return null;
    }
  }

  function addVibrantLights(scene, accent) {
    const ambient = new THREE.AmbientLight(0xffffff, 0.72);
    scene.add(ambient);

    const key = new THREE.DirectionalLight(0xffffff, 1.55);
    key.position.set(5, 7, 8);
    scene.add(key);

    const blueLight = new THREE.PointLight(accent === 'emerald' ? 0x10b981 : 0x3b82f6, 3.2, 26);
    blueLight.position.set(-5.5, 3, 5);
    scene.add(blueLight);

    const violetLight = new THREE.PointLight(0xa855f7, 2.6, 24);
    violetLight.position.set(5, -3.5, 4);
    scene.add(violetLight);

    const goldLight = new THREE.PointLight(0xfbbf24, 2.2, 22);
    goldLight.position.set(2, 4.5, 4);
    scene.add(goldLight);

    return { ambient, key, blueLight, violetLight, goldLight };
  }

  /**
   * 1. Auth Pages (Login & Register) — Vibrant Studio 3D Fintech World
   */
  Finance3D.initAuthScene = function (canvasId, options) {
    if (typeof THREE === 'undefined') return null;
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;

    const opts = options || {};
    const accent = opts.accent || 'blue';
    const mobile = isMobileDevice();
    const renderer = createSafeRenderer(canvas, mobile);
    if (!renderer) return null;

    const isDarkInit = document.documentElement.getAttribute('data-theme') !== 'light';
    let envMap = createColorfulStudioEnv(renderer, isDarkInit);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(42, window.innerWidth / window.innerHeight, 0.1, 80);
    camera.position.set(0, 0.1, 8.2);

    const lights = addVibrantLights(scene, accent);
    const heroGroup = new THREE.Group();
    scene.add(heroGroup);

    const allEnvMats = [];

    // 1. Centerpiece Holographic Metallic Neobank Card
    const card = buildRichBankCard(envMap, accent);
    card.rotation.set(0.14, -0.32, -0.05);
    heroGroup.add(card);
    allEnvMats.push(...card.userData.mats);

    // 2. Luminous Neon-Cyan & Violet-Emerald Orbital Rings
    const ringMat1 = makeGlossyMat(
      accent === 'emerald' ? 0x34d399 : 0x38bdf8,
      accent === 'emerald' ? 0x059669 : 0x0284c7,
      envMap, { emissiveIntensity: 0.45, metalness: 0.65, roughness: 0.1, transparent: true, opacity: 0.88 }
    );
    const ring1 = new THREE.Mesh(
      new THREE.TorusGeometry(2.26, 0.055, 18, mobile ? 64 : 96),
      ringMat1
    );
    ring1.rotation.set(1.18, 0.35, 0);
    heroGroup.add(ring1);
    allEnvMats.push(ringMat1);

    const ringMat2 = makeGlossyMat(
      accent === 'emerald' ? 0x60a5fa : 0xa78bfa,
      accent === 'emerald' ? 0x2563eb : 0x7c3aed,
      envMap, { emissiveIntensity: 0.4, metalness: 0.65, roughness: 0.12, transparent: true, opacity: 0.72 }
    );
    const ring2 = new THREE.Mesh(
      new THREE.TorusGeometry(2.74, 0.032, 14, mobile ? 56 : 84),
      ringMat2
    );
    ring2.rotation.set(-0.92, -0.4, 0.3);
    heroGroup.add(ring2);
    allEnvMats.push(ringMat2);

    // 3. Shiny 24K Gold Coin ($) & Emerald Coin (€)
    const goldCoin = buildGlossyCoin(0.48, 0.11, '$', '#fef08a', '#f59e0b', '#b45309', 0xf59e0b, envMap);
    goldCoin.position.set(1.92, 1.24, 0.72);
    heroGroup.add(goldCoin);
    allEnvMats.push(...goldCoin.userData.mats);

    const emeraldCoin = buildGlossyCoin(0.36, 0.09, '€', '#a7f3d0', '#10b981', '#047857', 0x10b981, envMap);
    emeraldCoin.position.set(-1.95, -0.98, 0.82);
    heroGroup.add(emeraldCoin);
    allEnvMats.push(...emeraldCoin.userData.mats);

    // 4. Glossy Iridescent Violet-Blue Crystal Gem (upper-left)
    const gemMat = makeGlossyMat(0x818cf8, 0x4f46e5, envMap, {
      emissiveIntensity: 0.35, metalness: 0.55, roughness: 0.08
    });
    const gem = new THREE.Mesh(new THREE.OctahedronGeometry(0.4, 0), gemMat);
    gem.position.set(-1.75, 1.32, 0.38);
    heroGroup.add(gem);
    allEnvMats.push(gemMat);

    // 5. Glossy Iridescent Twisted Liquid Ribbon (lower-right)
    const knotMat = makeGlossyMat(
      accent === 'emerald' ? 0x2dd4bf : 0x38bdf8,
      accent === 'emerald' ? 0x0d9488 : 0x2563eb,
      envMap, { emissiveIntensity: 0.32, metalness: 0.72, roughness: 0.09 }
    );
    const knot = new THREE.Mesh(
      new THREE.TorusKnotGeometry(0.34, 0.1, mobile ? 64 : 96, 16),
      knotMat
    );
    knot.position.set(1.62, -1.24, -0.2);
    heroGroup.add(knot);
    allEnvMats.push(knotMat);

    // 6. Vibrant Glowing 3D Rising Financial Bars
    const bars = [];
    const barHeights = [0.54, 0.88, 0.72, 1.2, 1.54];
    const barColors = [0x6366f1, 0x3b82f6, 0x06b6d4, 0x10b981, 0xf59e0b];
    barHeights.forEach((bh, idx) => {
      const bm = makeGlossyMat(barColors[idx], barColors[idx], envMap, {
        emissiveIntensity: 0.3, metalness: 0.35, roughness: 0.14, transparent: true, opacity: 0.9
      });
      const m = new THREE.Mesh(new THREE.BoxGeometry(0.24, bh, 0.24), bm);
      m.position.set(-1.88 + idx * 0.34, -1.56 + bh / 2, -1.05);
      m.userData.baseY = m.position.y;
      m.userData.phase = idx * 0.65;
      heroGroup.add(m);
      bars.push(m);
      allEnvMats.push(bm);
    });

    // 7. Sparkling Cyan/Gold Starlight Dust
    const pCount = mobile ? 48 : 110;
    const pPos = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pPos[i * 3] = (Math.random() - 0.5) * 16;
      pPos[i * 3 + 1] = (Math.random() - 0.5) * 10;
      pPos[i * 3 + 2] = (Math.random() - 0.5) * 8 - 1.5;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
    const pMat = new THREE.PointsMaterial({
      size: mobile ? 0.14 : 0.12,
      map: createSoftGlowDot(),
      transparent: true,
      opacity: isDarkInit ? 0.72 : 0.42,
      depthWrite: false,
      blending: isDarkInit ? THREE.AdditiveBlending : THREE.NormalBlending
    });
    const particles = new THREE.Points(pGeom, pMat);
    scene.add(particles);

    function applyLayout() {
      const w = window.innerWidth;
      const h = window.innerHeight;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h, false);

      if (w >= 992) {
        heroGroup.position.set(-2.15, 1.02, -0.35);
        heroGroup.scale.setScalar(w >= 1280 ? 0.78 : 0.68);
      } else {
        // Mobile: showcase card + gold coins cleanly right above the Liquid Glass login box
        heroGroup.position.set(0, 1.98, -1.1);
        heroGroup.scale.setScalar(0.64);
      }
    }
    applyLayout();

    let resizeTimer = null;
    window.addEventListener('resize', () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(applyLayout, 120);
    }, { passive: true });

    const pointer = { x: 0, y: 0, tx: 0, ty: 0 };
    if (!mobile) {
      window.addEventListener('pointermove', (e) => {
        pointer.tx = (e.clientX / window.innerWidth - 0.5) * 2;
        pointer.ty = (e.clientY / window.innerHeight - 0.5) * 2;
      }, { passive: true });
    }

    function applyTheme(theme) {
      const dark = theme === 'dark';
      const nextEnv = createColorfulStudioEnv(renderer, dark);
      if (nextEnv) {
        if (envMap && envMap.dispose) envMap.dispose();
        envMap = nextEnv;
        allEnvMats.forEach((m) => { if (m) { m.envMap = envMap; m.needsUpdate = true; } });
      }
      lights.ambient.intensity = dark ? 0.72 : 1.05;
      pMat.opacity = dark ? 0.72 : 0.42;
      pMat.blending = dark ? THREE.AdditiveBlending : THREE.NormalBlending;
    }

    let rafId = null;
    let clockTime = 0;
    let lastTs = performance.now();
    let frameTimes = [];
    let fpsCapped = false;
    const reduced = isReducedMotion();

    function renderFrame(dt) {
      clockTime += dt;
      pointer.x += (pointer.tx - pointer.x) * 0.05;
      pointer.y += (pointer.ty - pointer.y) * 0.05;

      card.position.y = Math.sin(clockTime * 1.15) * 0.16;
      card.rotation.y = -0.28 + Math.sin(clockTime * 0.55) * 0.26 + pointer.x * 0.25;
      card.rotation.x = 0.14 + Math.cos(clockTime * 0.65) * 0.08 + pointer.y * 0.15;

      ring1.rotation.z = clockTime * 0.22;
      ring1.rotation.x = 1.18 + Math.sin(clockTime * 0.35) * 0.08;
      ring2.rotation.z = -clockTime * 0.16;

      goldCoin.rotation.z = clockTime * 0.95;
      goldCoin.position.y = 1.24 + Math.sin(clockTime * 1.35) * 0.2;

      emeraldCoin.rotation.z = -clockTime * 0.85;
      emeraldCoin.position.y = -0.98 + Math.cos(clockTime * 1.25) * 0.18;

      gem.rotation.y = clockTime * 0.85;
      gem.rotation.x = clockTime * 0.45;
      gem.position.y = 1.32 + Math.cos(clockTime * 1.2) * 0.14;

      knot.rotation.x = clockTime * 0.55;
      knot.rotation.y = clockTime * 0.75;
      knot.position.y = -1.24 + Math.sin(clockTime * 1.3) * 0.14;

      for (let i = 0; i < bars.length; i++) {
        const b = bars[i];
        b.position.y = b.userData.baseY + Math.sin(clockTime * 1.45 + b.userData.phase) * 0.08;
      }

      particles.rotation.y = clockTime * 0.025 + pointer.x * 0.04;
      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (document.hidden || reduced) { rafId = null; return; }
      const rawDt = (ts - lastTs) / 1000;
      if (fpsCapped && rawDt < 0.033) { rafId = requestAnimationFrame(tick); return; }
      lastTs = ts;
      if (!fpsCapped && rawDt > 0) {
        frameTimes.push(rawDt);
        if (frameTimes.length >= 30) {
          const avg = frameTimes.reduce((a, b) => a + b, 0) / frameTimes.length;
          if (avg > 0.04) { renderer.setPixelRatio(1); fpsCapped = true; }
          frameTimes = [];
        }
      }
      renderFrame(Math.min(rawDt, 0.05));
      rafId = requestAnimationFrame(tick);
    }

    renderFrame(0.016);
    if (!reduced) rafId = requestAnimationFrame(tick);

    document.addEventListener('visibilitychange', () => {
      if (document.hidden && rafId) { cancelAnimationFrame(rafId); rafId = null; }
      else if (!document.hidden && !rafId && !reduced) { lastTs = performance.now(); rafId = requestAnimationFrame(tick); }
    });

    const inst = { applyTheme };
    Finance3D._instances.push(inst);
    return inst;
  };

  /**
   * 2. Full-Page Dashboard Background — Rich Colorful Glossy 3D Sculptures
   * Glowing sapphire, violet, emerald, and 24K gold 3D models floating behind
   * colorless translucent Apple iPhone Liquid Glass Dashboard cards!
   */
  Finance3D.initDashboardBgScene = function (canvasId) {
    if (typeof THREE === 'undefined') return null;
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;

    const mobile = isMobileDevice();
    const renderer = createSafeRenderer(canvas, mobile);
    if (!renderer) return null;

    const isDarkInit = document.documentElement.getAttribute('data-theme') !== 'light';
    let envMap = createColorfulStudioEnv(renderer, isDarkInit);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(44, window.innerWidth / window.innerHeight, 0.1, 80);
    camera.position.set(0, 0, 10.5);

    const lights = addVibrantLights(scene, 'blue');
    const world = new THREE.Group();
    scene.add(world);

    const objects = [];
    const allEnvMats = [];

    // 1. Deep Sapphire-Blue Twisted Liquid Ribbon (upper-right hero depth)
    const knotMat = makeGlossyMat(0x2563eb, 0x1e40af, envMap, { emissiveIntensity: 0.2, metalness: 0.62, roughness: 0.16, envIntensity: 1.25 });
    const knot = new THREE.Mesh(new THREE.TorusKnotGeometry(1.05, 0.28, mobile ? 64 : 100, 18), knotMat);
    knot.position.set(4.1, 2.2, -1.8);
    world.add(knot);
    objects.push({ mesh: knot, bx: 4.1, by: 2.2, rx: 0.2, ry: 0.28, amp: 0.22, spd: 0.7, ph: 0 });
    allEnvMats.push(knotMat);

    // 2. Royal Violet-Indigo Glossy Torus Ring (upper-left)
    const ringMat = makeGlossyMat(0x7c3aed, 0x5b21b6, envMap, { emissiveIntensity: 0.2, metalness: 0.58, roughness: 0.16, envIntensity: 1.25 });
    const ringBig = new THREE.Mesh(new THREE.TorusGeometry(1.38, 0.24, 20, mobile ? 52 : 76), ringMat);
    ringBig.position.set(-4.1, 1.9, -2.5);
    world.add(ringBig);
    objects.push({ mesh: ringBig, bx: -4.1, by: 1.9, rx: 0.16, ry: -0.22, amp: 0.24, spd: 0.62, ph: 1.4 });
    allEnvMats.push(ringMat);

    // 3. Warm 24K Metallic Gold 3D Coin ($) (center-right)
    const dashCoin = buildGlossyCoin(0.76, 0.16, '$', '#fde68a', '#d97706', '#92400e', 0xd97706, envMap);
    dashCoin.position.set(3.3, -1.8, -1.5);
    world.add(dashCoin);
    objects.push({ mesh: dashCoin, bx: 3.3, by: -1.8, rx: 0, ry: 0, rz: 0.55, amp: 0.24, spd: 0.8, ph: 2.2, isCoin: true });
    allEnvMats.push(...dashCoin.userData.mats);

    // 4. Deep Emerald Faceted Crystal Gem (lower-left)
    const gemMat = makeGlossyMat(0x059669, 0x047857, envMap, { emissiveIntensity: 0.2, metalness: 0.5, roughness: 0.14, envIntensity: 1.25 });
    const prism = new THREE.Mesh(new THREE.OctahedronGeometry(1.0, 0), gemMat);
    prism.position.set(-3.8, -2.2, -1.7);
    world.add(prism);
    objects.push({ mesh: prism, bx: -3.8, by: -2.2, rx: 0.22, ry: 0.3, amp: 0.22, spd: 0.65, ph: 3.1 });
    allEnvMats.push(gemMat);

    // 5. Deep Teal-Cyan Liquid Orb (center-top)
    const orbMat = makeGlossyMat(0x0284c7, 0x0369a1, envMap, { emissiveIntensity: 0.18, metalness: 0.56, roughness: 0.14, envIntensity: 1.2 });
    const orb = new THREE.Mesh(new THREE.SphereGeometry(0.68, 28, 28), orbMat);
    orb.position.set(0.4, 2.9, -2.9);
    world.add(orb);
    objects.push({ mesh: orb, bx: 0.4, by: 2.9, rx: 0.18, ry: -0.26, amp: 0.2, spd: 0.82, ph: 0.9 });
    allEnvMats.push(orbMat);

    // 6. Soft Plum-Rose Glossy Capsule (mid-left, deeper Z so it never glares behind table rows)
    const pillMat = makeGlossyMat(0xbe185d, 0x9d174d, envMap, { emissiveIntensity: 0.16, metalness: 0.52, roughness: 0.18, envIntensity: 1.15 });
    const pillGeom = typeof THREE.CapsuleGeometry === 'function'
      ? new THREE.CapsuleGeometry(0.32, 0.9, 12, 24)
      : new THREE.CylinderGeometry(0.32, 0.32, 1.32, 24);
    const pill = new THREE.Mesh(pillGeom, pillMat);
    pill.position.set(-1.5, -0.4, -3.0);
    pill.rotation.z = 0.65;
    world.add(pill);
    objects.push({ mesh: pill, bx: -1.5, by: -0.4, rx: 0.18, ry: 0.24, amp: 0.18, spd: 0.72, ph: 4.0 });
    allEnvMats.push(pillMat);

    // 7. Emerald-Teal Small Ring (bottom-center)
    const ringMiniMat = makeGlossyMat(0x10b981, 0x047857, envMap, { emissiveIntensity: 0.2, metalness: 0.6, roughness: 0.15, envIntensity: 1.2 });
    const ringMini = new THREE.Mesh(new THREE.TorusGeometry(0.68, 0.13, 16, 48), ringMiniMat);
    ringMini.position.set(0.8, -3.0, -2.2);
    world.add(ringMini);
    objects.push({ mesh: ringMini, bx: 0.8, by: -3.0, rx: -0.24, ry: 0.2, amp: 0.2, spd: 0.85, ph: 5.1 });
    allEnvMats.push(ringMiniMat);

    // 8. Soft Glowing Particles
    const pCount = mobile ? 36 : 75;
    const pPos = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pPos[i * 3] = (Math.random() - 0.5) * 18;
      pPos[i * 3 + 1] = (Math.random() - 0.5) * 12;
      pPos[i * 3 + 2] = (Math.random() - 0.5) * 6 - 2.5;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
    const pMat = new THREE.PointsMaterial({
      size: mobile ? 0.14 : 0.12,
      map: createSoftGlowDot(),
      transparent: true,
      opacity: isDarkInit ? 0.55 : 0.35,
      depthWrite: false,
      blending: isDarkInit ? THREE.AdditiveBlending : THREE.NormalBlending
    });
    const particles = new THREE.Points(pGeom, pMat);
    scene.add(particles);

    function resize() {
      const w = window.innerWidth;
      const h = window.innerHeight;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h, false);
      const spread = w < 768 ? 0.52 : (w < 1100 ? 0.78 : 1.0);
      objects.forEach((o) => { o.mesh.position.x = o.bx * spread; });
    }
    resize();

    let resizeTimer = null;
    window.addEventListener('resize', () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(resize, 150);
    }, { passive: true });

    let scrollTarget = 0;
    let scrollSmooth = 0;
    window.addEventListener('scroll', () => {
      const maxS = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      scrollTarget = window.scrollY / maxS;
    }, { passive: true });

    const pointer = { x: 0, y: 0, tx: 0, ty: 0 };
    if (!mobile) {
      window.addEventListener('pointermove', (e) => {
        pointer.tx = (e.clientX / window.innerWidth - 0.5) * 2;
        pointer.ty = (e.clientY / window.innerHeight - 0.5) * 2;
      }, { passive: true });
    }

    function applyTheme(theme) {
      const dark = theme === 'dark';
      const nextEnv = createColorfulStudioEnv(renderer, dark);
      if (nextEnv) {
        if (envMap && envMap.dispose) envMap.dispose();
        envMap = nextEnv;
        allEnvMats.forEach((m) => { if (m) { m.envMap = envMap; m.needsUpdate = true; } });
      }
      lights.ambient.intensity = dark ? 0.72 : 1.08;
      pMat.opacity = dark ? 0.55 : 0.35;
      pMat.blending = dark ? THREE.AdditiveBlending : THREE.NormalBlending;
    }

    let rafId = null;
    let t = 0;
    let lastTs = performance.now();
    let frameTimes = [];
    let fpsCapped = false;
    const reduced = isReducedMotion();

    function render(dt) {
      t += dt;
      scrollSmooth += (scrollTarget - scrollSmooth) * 0.06;
      pointer.x += (pointer.tx - pointer.x) * 0.04;
      pointer.y += (pointer.ty - pointer.y) * 0.04;

      world.position.y = (scrollSmooth - 0.5) * 1.5;
      world.rotation.y = pointer.x * 0.09 + scrollSmooth * 0.22;
      world.rotation.x = pointer.y * 0.06;

      for (let i = 0; i < objects.length; i++) {
        const o = objects[i];
        if (o.isCoin) {
          o.mesh.rotation.z = t * o.rz + o.ph;
        } else {
          o.mesh.rotation.x = t * o.rx + o.ph;
          o.mesh.rotation.y = t * o.ry + o.ph;
        }
        o.mesh.position.y = o.by + Math.sin(t * o.spd + o.ph) * o.amp;
      }
      particles.rotation.y = t * 0.02;
      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (document.hidden || reduced) { rafId = null; return; }
      const rawDt = (ts - lastTs) / 1000;
      const minStep = fpsCapped ? 0.036 : 0.024;
      if (rawDt < minStep) { rafId = requestAnimationFrame(tick); return; }
      lastTs = ts;
      if (!fpsCapped && rawDt > 0) {
        frameTimes.push(rawDt);
        if (frameTimes.length >= 25) {
          const avg = frameTimes.reduce((a, b) => a + b, 0) / frameTimes.length;
          if (avg > 0.045) { renderer.setPixelRatio(1); fpsCapped = true; }
          frameTimes = [];
        }
      }
      render(Math.min(rawDt, 0.05));
      rafId = requestAnimationFrame(tick);
    }

    render(0.016);
    if (!reduced) rafId = requestAnimationFrame(tick);

    document.addEventListener('visibilitychange', () => {
      if (document.hidden && rafId) { cancelAnimationFrame(rafId); rafId = null; }
      else if (!document.hidden && !rafId && !reduced) { lastTs = performance.now(); rafId = requestAnimationFrame(tick); }
    });

    const inst = { applyTheme };
    Finance3D._instances.push(inst);
    return inst;
  };

  Finance3D.setTheme = function (theme) {
    Finance3D._theme = theme;
    Finance3D._instances.forEach((inst) => inst.applyTheme && inst.applyTheme(theme));
  };

  global.Finance3D = Finance3D;
})(window);
