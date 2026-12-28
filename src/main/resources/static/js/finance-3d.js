/**
 * Finance.yeta.uz — Apple Liquid Glass Procedural 3D WebGL Engine (Three.js)
 * Renders colorless refractive crystal glass sculptures across Auth & Dashboard pages.
 * Zero external .glb downloads, single lightweight WebGL context, GPU FPS governor,
 * mobile-adaptive DPR, tab-visibility auto-pause, and prefers-reduced-motion support.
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
   * Generates a lightweight procedural studio environment map so colorless glass
   * catches authentic white/silver iPhone Liquid Glass reflections without external HDRIs.
   */
  function createStudioEnvMap(renderer, isDark) {
    try {
      const c = document.createElement('canvas');
      c.width = 256;
      c.height = 128;
      const ctx = c.getContext('2d');

      const bg = ctx.createLinearGradient(0, 0, 0, 128);
      if (isDark) {
        bg.addColorStop(0, '#1e293b');
        bg.addColorStop(0.5, '#090d16');
        bg.addColorStop(1, '#111827');
      } else {
        bg.addColorStop(0, '#ffffff');
        bg.addColorStop(0.5, '#cbd5e1');
        bg.addColorStop(1, '#e2e8f0');
      }
      ctx.fillStyle = bg;
      ctx.fillRect(0, 0, 256, 128);

      // Crisp studio softbox light strips (create Apple-style glass specular lines)
      ctx.fillStyle = 'rgba(255, 255, 255, 0.95)';
      ctx.fillRect(18, 12, 72, 16);
      ctx.fillRect(156, 22, 82, 14);
      ctx.fillStyle = 'rgba(226, 232, 240, 0.72)';
      ctx.fillRect(60, 88, 110, 12);

      // Subtle pearlescent silver-ice specular accents
      const r1 = ctx.createRadialGradient(200, 64, 4, 200, 64, 44);
      r1.addColorStop(0, 'rgba(255, 255, 255, 0.9)');
      r1.addColorStop(1, 'rgba(255, 255, 255, 0)');
      ctx.fillStyle = r1;
      ctx.fillRect(140, 15, 116, 100);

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

  /**
   * Pure colorless crystal Liquid Glass material (fast single-pass PBR, 60fps on mobile)
   */
  function createLiquidGlassMaterial(envMap, opts) {
    const o = opts || {};
    return new THREE.MeshPhysicalMaterial({
      color: o.color || 0xffffff,
      metalness: o.metalness !== undefined ? o.metalness : 0.14,
      roughness: o.roughness !== undefined ? o.roughness : 0.05,
      clearcoat: 1.0,
      clearcoatRoughness: 0.04,
      reflectivity: 1.0,
      envMap: envMap || null,
      envMapIntensity: o.envIntensity || 1.65,
      transparent: true,
      opacity: o.opacity !== undefined ? o.opacity : 0.28,
      depthWrite: false,
      side: THREE.DoubleSide
    });
  }

  /**
   * Subtle glowing crystal rim wireframe/shell helper to emphasize colorless glass edges
   */
  function createGlassRimMaterial(opacity) {
    return new THREE.MeshBasicMaterial({
      color: 0xffffff,
      transparent: true,
      opacity: opacity || 0.12,
      wireframe: false,
      depthWrite: false
    });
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
   * Transparent Colorless Frosted Glass Bank Card Texture (Apple Card / Liquid Glass look)
   */
  function createLiquidCardTexture(isDark) {
    const c = document.createElement('canvas');
    c.width = 512;
    c.height = 320;
    const ctx = c.getContext('2d');

    // Translucent frosted crystal surface
    const grad = ctx.createLinearGradient(0, 0, 512, 320);
    if (isDark) {
      grad.addColorStop(0, 'rgba(255, 255, 255, 0.28)');
      grad.addColorStop(0.45, 'rgba(226, 232, 240, 0.14)');
      grad.addColorStop(1, 'rgba(255, 255, 255, 0.24)');
    } else {
      grad.addColorStop(0, 'rgba(255, 255, 255, 0.72)');
      grad.addColorStop(0.5, 'rgba(241, 245, 249, 0.45)');
      grad.addColorStop(1, 'rgba(255, 255, 255, 0.68)');
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 512, 320);

    // Diagonal glass light sweep
    const sweep = ctx.createLinearGradient(0, 0, 380, 260);
    sweep.addColorStop(0, 'rgba(255, 255, 255, 0.42)');
    sweep.addColorStop(0.45, 'rgba(255, 255, 255, 0.04)');
    sweep.addColorStop(1, 'rgba(255, 255, 255, 0.22)');
    ctx.fillStyle = sweep;
    ctx.fillRect(0, 0, 512, 320);

    // Subtle frosted border inside card
    ctx.strokeStyle = isDark ? 'rgba(255, 255, 255, 0.55)' : 'rgba(255, 255, 255, 0.9)';
    ctx.lineWidth = 4;
    ctx.strokeRect(4, 4, 504, 312);

    // Silver-Platinum EMV Chip
    const chipGrad = ctx.createLinearGradient(42, 108, 108, 156);
    chipGrad.addColorStop(0, '#ffffff');
    chipGrad.addColorStop(0.5, '#cbd5e1');
    chipGrad.addColorStop(1, '#94a3b8');
    ctx.fillStyle = chipGrad;
    ctx.beginPath();
    if (typeof ctx.roundRect === 'function') ctx.roundRect(42, 108, 66, 48, 9);
    else ctx.rect(42, 108, 66, 48);
    ctx.fill();
    ctx.strokeStyle = 'rgba(51, 65, 85, 0.42)';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(42, 124); ctx.lineTo(108, 124);
    ctx.moveTo(42, 140); ctx.lineTo(108, 140);
    ctx.moveTo(64, 108); ctx.lineTo(64, 156);
    ctx.moveTo(86, 108); ctx.lineTo(86, 156);
    ctx.stroke();

    const ink = isDark ? '#ffffff' : '#0f172a';
    const subInk = isDark ? 'rgba(255, 255, 255, 0.76)' : 'rgba(15, 23, 42, 0.65)';

    // Brand
    ctx.fillStyle = ink;
    ctx.font = '800 24px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('FINANCE', 42, 62);
    ctx.fillStyle = subInk;
    ctx.font = '700 13px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('YETA.UZ', 164, 60);

    // Contactless waves
    ctx.strokeStyle = subInk;
    ctx.lineWidth = 2.4;
    for (let r = 8; r <= 20; r += 6) {
      ctx.beginPath();
      ctx.arc(446, 56, r, -0.65, 0.65);
      ctx.stroke();
    }

    // Masked card number
    ctx.fillStyle = ink;
    ctx.font = '600 22px ui-monospace, SFMono-Regular, monospace';
    ctx.fillText('••••  ••••  ••••  2026', 42, 212);

    // Footer
    ctx.fillStyle = subInk;
    ctx.font = '600 11px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('SMART WEALTH', 42, 254);
    ctx.fillStyle = ink;
    ctx.font = '700 16px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('UZS • USD • AI', 42, 278);

    // Frosted overlapping glass emblem rings
    ctx.strokeStyle = ink;
    ctx.lineWidth = 2.5;
    ctx.beginPath(); ctx.arc(432, 268, 15, 0, Math.PI * 2); ctx.stroke();
    ctx.beginPath(); ctx.arc(448, 268, 15, 0, Math.PI * 2); ctx.stroke();

    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 4;
    return tex;
  }

  function createSoftDotTexture() {
    const c = document.createElement('canvas');
    c.width = 64;
    c.height = 64;
    const ctx = c.getContext('2d');
    const g = ctx.createRadialGradient(32, 32, 1, 32, 32, 30);
    g.addColorStop(0, 'rgba(255,255,255,0.95)');
    g.addColorStop(0.45, 'rgba(226,232,240,0.45)');
    g.addColorStop(1, 'rgba(255,255,255,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 64, 64);
    return new THREE.CanvasTexture(c);
  }

  function buildLiquidGlassCard(envMap, isDark) {
    const group = new THREE.Group();
    const w = 3.15, h = 1.98, r = 0.2;
    const shape = createRoundedRectShape(w, h, r);
    const extrudeGeom = new THREE.ExtrudeGeometry(shape, {
      depth: 0.08,
      bevelEnabled: true,
      bevelThickness: 0.028,
      bevelSize: 0.028,
      bevelSegments: 4
    });
    extrudeGeom.center();

    const edgeMat = createLiquidGlassMaterial(envMap, {
      opacity: isDark ? 0.34 : 0.45,
      roughness: 0.04,
      metalness: 0.2,
      envIntensity: 1.9
    });
    group.add(new THREE.Mesh(extrudeGeom, edgeMat));

    const cardTex = createLiquidCardTexture(isDark);
    const faceMat = new THREE.MeshPhysicalMaterial({
      map: cardTex,
      transparent: true,
      opacity: isDark ? 0.88 : 0.92,
      metalness: 0.12,
      roughness: 0.14,
      clearcoat: 1.0,
      clearcoatRoughness: 0.06,
      envMap: envMap || null,
      envMapIntensity: 1.35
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
    frontFace.position.z = 0.072;
    group.add(frontFace);

    const backFace = new THREE.Mesh(faceGeom, faceMat);
    backFace.rotation.y = Math.PI;
    backFace.position.z = -0.072;
    group.add(backFace);

    group.userData.faceMat = faceMat;
    group.userData.edgeMat = edgeMat;
    return group;
  }

  function createSafeRenderer(canvas, mobile) {
    try {
      const renderer = new THREE.WebGLRenderer({
        canvas: canvas,
        antialias: !mobile,
        alpha: true,
        powerPreference: mobile ? 'default' : 'high-performance'
      });
      const maxDpr = mobile ? 1.25 : 1.65;
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr));
      if ('outputColorSpace' in renderer && THREE.SRGBColorSpace) {
        renderer.outputColorSpace = THREE.SRGBColorSpace;
      } else if ('outputEncoding' in renderer && THREE.sRGBEncoding) {
        renderer.outputEncoding = THREE.sRGBEncoding;
      }
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.05;
      return renderer;
    } catch (e) {
      return null;
    }
  }

  function addStudioLights(scene) {
    const ambient = new THREE.AmbientLight(0xffffff, 0.7);
    scene.add(ambient);

    const key = new THREE.DirectionalLight(0xffffff, 1.85);
    key.position.set(5, 7, 8);
    scene.add(key);

    const rimLeft = new THREE.PointLight(0xe2e8f0, 2.4, 28);
    rimLeft.position.set(-6, 3.5, 5);
    scene.add(rimLeft);

    const rimBottom = new THREE.PointLight(0xf8fafc, 1.8, 24);
    rimBottom.position.set(4.5, -4, 4);
    scene.add(rimBottom);

    return { ambient, key, rimLeft, rimBottom };
  }

  /**
   * 1. Auth Pages (Login & Register) — Colorless Liquid Glass 3D Showcase
   */
  Finance3D.initAuthScene = function (canvasId) {
    if (typeof THREE === 'undefined') return null;
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;

    const mobile = isMobileDevice();
    const renderer = createSafeRenderer(canvas, mobile);
    if (!renderer) return null;

    const isDarkInit = document.documentElement.getAttribute('data-theme') !== 'light';
    let envMap = createStudioEnvMap(renderer, isDarkInit);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(42, window.innerWidth / window.innerHeight, 0.1, 80);
    camera.position.set(0, 0.1, 8.2);

    const lights = addStudioLights(scene);

    const heroGroup = new THREE.Group();
    scene.add(heroGroup);

    // 1. Centerpiece Frosted Colorless Liquid Glass Card
    const card = buildLiquidGlassCard(envMap, isDarkInit);
    card.rotation.set(0.14, -0.32, -0.05);
    heroGroup.add(card);

    // 2. Colorless Crystal Liquid Glass Materials
    const glassMatClear = createLiquidGlassMaterial(envMap, { opacity: 0.25, roughness: 0.04, envIntensity: 1.9 });
    const glassMatFrosted = createLiquidGlassMaterial(envMap, { opacity: 0.34, roughness: 0.14, envIntensity: 1.65 });
    const glassMatRing = createLiquidGlassMaterial(envMap, { opacity: 0.32, roughness: 0.05, envIntensity: 2.0 });

    // 3. Clear Orbital Glass Rings
    const ring1 = new THREE.Mesh(
      new THREE.TorusGeometry(2.3, 0.065, mobile ? 14 : 22, mobile ? 48 : 80),
      glassMatRing
    );
    ring1.rotation.set(1.18, 0.35, 0);
    heroGroup.add(ring1);

    const ring2 = new THREE.Mesh(
      new THREE.TorusGeometry(2.82, 0.032, 12, mobile ? 44 : 72),
      glassMatClear
    );
    ring2.rotation.set(-0.92, -0.4, 0.3);
    heroGroup.add(ring2);

    // 4. Floating Colorless Liquid Glass Spheres (iPhone droplet orbs)
    const orb1 = new THREE.Mesh(new THREE.SphereGeometry(0.46, mobile ? 20 : 32, mobile ? 20 : 32), glassMatClear);
    orb1.position.set(1.92, 1.25, 0.75);
    heroGroup.add(orb1);

    const orb2 = new THREE.Mesh(new THREE.SphereGeometry(0.32, mobile ? 18 : 28, mobile ? 18 : 28), glassMatFrosted);
    orb2.position.set(-2.05, -0.95, 0.85);
    heroGroup.add(orb2);

    // 5. Faceted Clear Crystal Gem (Icosahedron)
    const gem = new THREE.Mesh(new THREE.IcosahedronGeometry(0.44, 0), glassMatClear);
    gem.position.set(-1.75, 1.38, 0.35);
    heroGroup.add(gem);

    // 6. Sculpted Colorless Liquid Glass Knot (bottom-right accent)
    const knot = new THREE.Mesh(
      new THREE.TorusKnotGeometry(0.36, 0.11, mobile ? 48 : 84, 14),
      glassMatFrosted
    );
    knot.position.set(1.65, -1.22, -0.25);
    heroGroup.add(knot);

    // 7. Ascending Clear Frosted Glass Bars
    const bars = [];
    [0.52, 0.85, 0.68, 1.18, 1.5].forEach((bh, idx) => {
      const m = new THREE.Mesh(new THREE.BoxGeometry(0.24, bh, 0.24), glassMatFrosted);
      m.position.set(-1.9 + idx * 0.34, -1.55 + bh / 2, -1.1);
      m.userData.baseY = m.position.y;
      m.userData.phase = idx * 0.65;
      heroGroup.add(m);
      bars.push(m);
    });

    // 8. Soft Crystal Dust Particles
    const pCount = mobile ? 45 : 95;
    const pPos = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pPos[i * 3] = (Math.random() - 0.5) * 16;
      pPos[i * 3 + 1] = (Math.random() - 0.5) * 10;
      pPos[i * 3 + 2] = (Math.random() - 0.5) * 8 - 1.5;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
    const pMat = new THREE.PointsMaterial({
      size: mobile ? 0.12 : 0.1,
      map: createSoftDotTexture(),
      transparent: true,
      opacity: isDarkInit ? 0.5 : 0.3,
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
        heroGroup.position.set(-2.15, 1.05, -0.35);
        heroGroup.scale.setScalar(w >= 1280 ? 0.78 : 0.68);
      } else {
        heroGroup.position.set(0, 1.78, -1.25);
        heroGroup.scale.setScalar(0.68);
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
      const nextEnv = createStudioEnvMap(renderer, dark);
      if (nextEnv) {
        if (envMap && envMap.dispose) envMap.dispose();
        envMap = nextEnv;
        [glassMatClear, glassMatFrosted, glassMatRing, card.userData.edgeMat, card.userData.faceMat].forEach((m) => {
          if (m) { m.envMap = envMap; m.needsUpdate = true; }
        });
      }
      if (card.userData.faceMat) {
        const oldMap = card.userData.faceMat.map;
        card.userData.faceMat.map = createLiquidCardTexture(dark);
        card.userData.faceMat.needsUpdate = true;
        if (oldMap && oldMap.dispose) oldMap.dispose();
      }
      lights.ambient.intensity = dark ? 0.65 : 1.05;
      pMat.opacity = dark ? 0.5 : 0.28;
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

      card.position.y = Math.sin(clockTime * 1.1) * 0.16;
      card.rotation.y = -0.3 + Math.sin(clockTime * 0.5) * 0.24 + pointer.x * 0.25;
      card.rotation.x = 0.14 + Math.cos(clockTime * 0.65) * 0.08 + pointer.y * 0.15;

      ring1.rotation.z = clockTime * 0.2;
      ring1.rotation.x = 1.18 + Math.sin(clockTime * 0.35) * 0.08;
      ring2.rotation.z = -clockTime * 0.15;

      orb1.position.y = 1.25 + Math.sin(clockTime * 1.3) * 0.2;
      orb2.position.y = -0.95 + Math.cos(clockTime * 1.2) * 0.18;

      gem.rotation.y = clockTime * 0.75;
      gem.rotation.x = clockTime * 0.4;
      gem.position.y = 1.38 + Math.cos(clockTime * 1.15) * 0.14;

      knot.rotation.x = clockTime * 0.55;
      knot.rotation.y = clockTime * 0.7;
      knot.position.y = -1.22 + Math.sin(clockTime * 1.25) * 0.15;

      for (let i = 0; i < bars.length; i++) {
        const b = bars[i];
        b.position.y = b.userData.baseY + Math.sin(clockTime * 1.4 + b.userData.phase) * 0.07;
      }

      particles.rotation.y = clockTime * 0.025 + pointer.x * 0.04;
      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (document.hidden || reduced) {
        rafId = null;
        return;
      }
      const rawDt = (ts - lastTs) / 1000;
      if (fpsCapped && rawDt < 0.033) {
        rafId = requestAnimationFrame(tick);
        return;
      }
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
   * 2. Full-Page Dashboard Background — Floating Colorless Apple Liquid Glass 3D Sculptures
   * Shines softly behind every frosted transparent Dashboard card with gentle scroll parallax
   * and locked 60fps zero-lag performance on mobile & desktop.
   */
  Finance3D.initDashboardBgScene = function (canvasId) {
    if (typeof THREE === 'undefined') return null;
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;

    const mobile = isMobileDevice();
    const renderer = createSafeRenderer(canvas, mobile);
    if (!renderer) return null;

    const isDarkInit = document.documentElement.getAttribute('data-theme') !== 'light';
    let envMap = createStudioEnvMap(renderer, isDarkInit);

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(44, window.innerWidth / window.innerHeight, 0.1, 80);
    camera.position.set(0, 0, 10.5);

    const lights = addStudioLights(scene);

    const glassClear = createLiquidGlassMaterial(envMap, {
      opacity: isDarkInit ? 0.24 : 0.36,
      roughness: 0.04,
      metalness: 0.16,
      envIntensity: 1.95
    });
    const glassSoft = createLiquidGlassMaterial(envMap, {
      opacity: isDarkInit ? 0.19 : 0.3,
      roughness: 0.12,
      metalness: 0.12,
      envIntensity: 1.65
    });

    const world = new THREE.Group();
    scene.add(world);

    // Rich collection of colorless iOS Liquid Glass 3D forms across full viewport
    const objects = [];

    // 1. Iconic Twisted Liquid Glass Ribbon (TorusKnot — upper-right hero depth)
    const knot = new THREE.Mesh(
      new THREE.TorusKnotGeometry(1.15, 0.32, mobile ? 56 : 100, mobile ? 14 : 20),
      glassClear
    );
    knot.position.set(4.1, 2.2, -1.2);
    world.add(knot);
    objects.push({ mesh: knot, bx: 4.1, by: 2.2, rx: 0.22, ry: 0.32, amp: 0.25, spd: 0.75, ph: 0 });

    // 2. Large Refractive Crystal Torus Ring (upper-left)
    const ringBig = new THREE.Mesh(
      new THREE.TorusGeometry(1.55, 0.28, mobile ? 16 : 24, mobile ? 44 : 72),
      glassSoft
    );
    ringBig.position.set(-4.3, 1.9, -2.0);
    world.add(ringBig);
    objects.push({ mesh: ringBig, bx: -4.3, by: 1.9, rx: 0.18, ry: -0.24, amp: 0.28, spd: 0.65, ph: 1.4 });

    // 3. Glossy Liquid Glass Droplet Sphere (center-right)
    const droplet1 = new THREE.Mesh(
      new THREE.SphereGeometry(0.95, mobile ? 20 : 32, mobile ? 20 : 32),
      glassClear
    );
    droplet1.position.set(3.2, -2.1, -0.6);
    world.add(droplet1);
    objects.push({ mesh: droplet1, bx: 3.2, by: -2.1, rx: 0.1, ry: 0.15, amp: 0.3, spd: 0.85, ph: 2.2 });

    // 4. Faceted Clear Crystal Prism (lower-left)
    const prism = new THREE.Mesh(new THREE.IcosahedronGeometry(1.15, 0), glassClear);
    prism.position.set(-3.8, -2.3, -1.0);
    world.add(prism);
    objects.push({ mesh: prism, bx: -3.8, by: -2.3, rx: 0.25, ry: 0.35, amp: 0.24, spd: 0.7, ph: 3.1 });

    // 5. Floating Glass Diamond (center-top depth)
    const diamond = new THREE.Mesh(new THREE.OctahedronGeometry(0.72, 0), glassSoft);
    diamond.position.set(0.3, 2.8, -2.6);
    world.add(diamond);
    objects.push({ mesh: diamond, bx: 0.3, by: 2.8, rx: 0.3, ry: -0.4, amp: 0.22, spd: 0.9, ph: 0.9 });

    // 6. Sleek Liquid Glass Capsule / Pill (mid-left)
    const pillGeom = typeof THREE.CapsuleGeometry === 'function'
      ? new THREE.CapsuleGeometry(0.38, 1.05, 10, 20)
      : new THREE.CylinderGeometry(0.38, 0.38, 1.5, 20);
    const pill = new THREE.Mesh(pillGeom, glassClear);
    pill.position.set(-1.4, -0.5, -2.2);
    pill.rotation.z = 0.65;
    world.add(pill);
    objects.push({ mesh: pill, bx: -1.4, by: -0.5, rx: 0.2, ry: 0.28, amp: 0.2, spd: 0.8, ph: 4.0 });

    // 7. Small Clear Glass Ring (bottom-center)
    const ringMini = new THREE.Mesh(
      new THREE.TorusGeometry(0.75, 0.14, 12, mobile ? 32 : 52),
      glassClear
    );
    ringMini.position.set(0.8, -3.1, -1.5);
    world.add(ringMini);
    objects.push({ mesh: ringMini, bx: 0.8, by: -3.1, rx: -0.28, ry: 0.22, amp: 0.22, spd: 0.95, ph: 5.1 });

    // 8. Soft floating crystal sparkles
    const pCount = mobile ? 32 : 68;
    const pPos = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pPos[i * 3] = (Math.random() - 0.5) * 18;
      pPos[i * 3 + 1] = (Math.random() - 0.5) * 12;
      pPos[i * 3 + 2] = (Math.random() - 0.5) * 6 - 2.5;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pPos, 3));
    const pMat = new THREE.PointsMaterial({
      size: mobile ? 0.13 : 0.11,
      map: createSoftDotTexture(),
      transparent: true,
      opacity: isDarkInit ? 0.38 : 0.26,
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
      // Compress X spread gracefully on narrow phones so glass sculptures stay right in view!
      const spread = w < 768 ? 0.52 : (w < 1100 ? 0.78 : 1.0);
      objects.forEach((o) => {
        o.mesh.position.x = o.bx * spread;
      });
    }
    resize();

    let resizeTimer = null;
    window.addEventListener('resize', () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(resize, 150);
    }, { passive: true });

    // Smooth scroll & mouse parallax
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
      const nextEnv = createStudioEnvMap(renderer, dark);
      if (nextEnv) {
        if (envMap && envMap.dispose) envMap.dispose();
        envMap = nextEnv;
        glassClear.envMap = envMap;
        glassSoft.envMap = envMap;
      }
      glassClear.opacity = dark ? 0.24 : 0.38;
      glassSoft.opacity = dark ? 0.19 : 0.32;
      glassClear.needsUpdate = true;
      glassSoft.needsUpdate = true;
      lights.ambient.intensity = dark ? 0.65 : 1.1;
      pMat.opacity = dark ? 0.38 : 0.26;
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

      world.position.y = (scrollSmooth - 0.5) * 1.4;
      world.rotation.y = pointer.x * 0.09 + scrollSmooth * 0.22;
      world.rotation.x = pointer.y * 0.06;

      for (let i = 0; i < objects.length; i++) {
        const o = objects[i];
        o.mesh.rotation.x = t * o.rx + o.ph;
        o.mesh.rotation.y = t * o.ry + o.ph;
        o.mesh.position.y = o.by + Math.sin(t * o.spd + o.ph) * o.amp;
      }
      particles.rotation.y = t * 0.02;
      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (document.hidden || reduced) {
        rafId = null;
        return;
      }
      const rawDt = (ts - lastTs) / 1000;
      // Smooth ~40fps cap on full-page background keeps charts, modals & scrolling 100% lag-free
      const minStep = fpsCapped ? 0.036 : 0.024;
      if (rawDt < minStep) {
        rafId = requestAnimationFrame(tick);
        return;
      }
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
