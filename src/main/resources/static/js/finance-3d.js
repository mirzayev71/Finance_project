/**
 * Finance.yeta.uz — Lightweight Procedural 3D Fintech WebGL Engine (Three.js)
 * Zero external .glb downloads, GPU-throttled, auto-pauses when hidden/offscreen,
 * respects prefers-reduced-motion, and adapts quality for mobile smoothness.
 */
(function (global) {
  'use strict';

  const Finance3D = {
    _instances: [],
    _paused: false,
    _theme: 'dark'
  };

  function isReducedMotion() {
    return window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  function isMobileDevice() {
    return window.innerWidth < 768 || (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4);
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

  function createCardTexture(accent) {
    const c = document.createElement('canvas');
    c.width = 512;
    c.height = 320;
    const ctx = c.getContext('2d');

    // Deep luxury metallic gradient
    const grad = ctx.createLinearGradient(0, 0, 512, 320);
    if (accent === 'emerald') {
      grad.addColorStop(0, '#064e3b');
      grad.addColorStop(0.48, '#0f766e');
      grad.addColorStop(1, '#1d4ed8');
    } else {
      grad.addColorStop(0, '#0f172a');
      grad.addColorStop(0.5, '#1e3a8a');
      grad.addColorStop(1, '#2563eb');
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 512, 320);

    // Subtle holographic sheen circles
    const glow1 = ctx.createRadialGradient(410, 60, 10, 410, 60, 210);
    glow1.addColorStop(0, 'rgba(56, 189, 248, 0.42)');
    glow1.addColorStop(1, 'rgba(56, 189, 248, 0)');
    ctx.fillStyle = glow1;
    ctx.fillRect(0, 0, 512, 320);

    const glow2 = ctx.createRadialGradient(90, 280, 10, 90, 280, 190);
    glow2.addColorStop(0, 'rgba(16, 185, 129, 0.36)');
    glow2.addColorStop(1, 'rgba(16, 185, 129, 0)');
    ctx.fillStyle = glow2;
    ctx.fillRect(0, 0, 512, 320);

    // Subtle geometric wave lines
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.08)';
    ctx.lineWidth = 1.5;
    for (let i = 0; i < 6; i++) {
      ctx.beginPath();
      ctx.arc(440, 260, 70 + i * 28, Math.PI, Math.PI * 1.65);
      ctx.stroke();
    }

    // Gold EMV Chip
    const chipGrad = ctx.createLinearGradient(42, 108, 108, 154);
    chipGrad.addColorStop(0, '#fde68a');
    chipGrad.addColorStop(0.5, '#f59e0b');
    chipGrad.addColorStop(1, '#d97706');
    ctx.fillStyle = chipGrad;
    ctx.beginPath();
    if (typeof ctx.roundRect === 'function') ctx.roundRect(42, 108, 66, 48, 9);
    else ctx.rect(42, 108, 66, 48);
    ctx.fill();
    ctx.strokeStyle = 'rgba(120, 53, 15, 0.45)';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(42, 124); ctx.lineTo(108, 124);
    ctx.moveTo(42, 140); ctx.lineTo(108, 140);
    ctx.moveTo(64, 108); ctx.lineTo(64, 156);
    ctx.moveTo(86, 108); ctx.lineTo(86, 156);
    ctx.stroke();

    // Brand label
    ctx.fillStyle = '#ffffff';
    ctx.font = '800 24px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('FINANCE', 42, 62);
    ctx.fillStyle = 'rgba(147, 197, 253, 0.95)';
    ctx.font = '700 14px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('YETA.UZ • PRO AI', 162, 60);

    // Contactless symbol top-right
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.72)';
    ctx.lineWidth = 2.5;
    for (let r = 8; r <= 20; r += 6) {
      ctx.beginPath();
      ctx.arc(446, 56, r, -0.65, 0.65);
      ctx.stroke();
    }

    // Masked card digits
    ctx.fillStyle = 'rgba(255, 255, 255, 0.9)';
    ctx.font = '600 22px ui-monospace, SFMono-Regular, monospace';
    ctx.fillText('••••  ••••  ••••  2026', 42, 212);

    // Footer metadata
    ctx.fillStyle = 'rgba(255, 255, 255, 0.58)';
    ctx.font = '600 11px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('SMART WEALTH', 42, 254);
    ctx.fillText('MULTI-CURRENCY', 330, 254);

    ctx.fillStyle = '#ffffff';
    ctx.font = '700 16px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.fillText('UZS • USD • AI', 42, 278);

    // Dual neon circles badge
    ctx.fillStyle = 'rgba(16, 185, 129, 0.85)';
    ctx.beginPath(); ctx.arc(432, 268, 16, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = 'rgba(56, 189, 248, 0.82)';
    ctx.beginPath(); ctx.arc(452, 268, 16, 0, Math.PI * 2); ctx.fill();

    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 4;
    return tex;
  }

  function createCoinTexture(symbol, bgTop, bgBot) {
    const c = document.createElement('canvas');
    c.width = 256;
    c.height = 256;
    const ctx = c.getContext('2d');

    const grad = ctx.createRadialGradient(100, 90, 12, 128, 128, 130);
    grad.addColorStop(0, bgTop || '#fef08a');
    grad.addColorStop(0.65, bgBot || '#f59e0b');
    grad.addColorStop(1, '#b45309');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 256, 256);

    ctx.strokeStyle = 'rgba(255, 255, 255, 0.55)';
    ctx.lineWidth = 8;
    ctx.beginPath();
    ctx.arc(128, 128, 102, 0, Math.PI * 2);
    ctx.stroke();

    ctx.strokeStyle = 'rgba(120, 53, 15, 0.35)';
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.arc(128, 128, 90, 0, Math.PI * 2);
    ctx.stroke();

    ctx.fillStyle = '#78350f';
    ctx.font = '800 96px "Plus Jakarta Sans", system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(symbol, 130, 134);

    ctx.fillStyle = '#fffbeb';
    ctx.fillText(symbol, 127, 131);

    const tex = new THREE.CanvasTexture(c);
    tex.anisotropy = 2;
    return tex;
  }

  function createSoftDotTexture() {
    const c = document.createElement('canvas');
    c.width = 64;
    c.height = 64;
    const ctx = c.getContext('2d');
    const g = ctx.createRadialGradient(32, 32, 2, 32, 32, 30);
    g.addColorStop(0, 'rgba(255,255,255,1)');
    g.addColorStop(0.45, 'rgba(147,197,253,0.75)');
    g.addColorStop(1, 'rgba(59,130,246,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 64, 64);
    return new THREE.CanvasTexture(c);
  }

  function buildNeobankCard(accent) {
    const group = new THREE.Group();
    const w = 3.15, h = 1.98, r = 0.19;
    const shape = createRoundedRectShape(w, h, r);
    const extrudeGeom = new THREE.ExtrudeGeometry(shape, {
      depth: 0.08,
      bevelEnabled: true,
      bevelThickness: 0.025,
      bevelSize: 0.025,
      bevelSegments: 3
    });
    extrudeGeom.center();

    const edgeMat = new THREE.MeshStandardMaterial({
      color: accent === 'emerald' ? 0x34d399 : 0x60a5fa,
      metalness: 0.85,
      roughness: 0.22
    });

    const bodyMesh = new THREE.Mesh(extrudeGeom, edgeMat);
    group.add(bodyMesh);

    // Front & back crisp textured faces
    const cardTex = createCardTexture(accent);
    const faceMat = new THREE.MeshPhysicalMaterial({
      map: cardTex,
      metalness: 0.22,
      roughness: 0.34,
      clearcoat: 0.65,
      clearcoatRoughness: 0.22
    });

    const faceGeom = new THREE.ShapeGeometry(shape);
    // Normalize UVs from [-w/2, w/2] to [0, 1]
    const pos = faceGeom.attributes.position;
    const uvs = new Float32Array(pos.count * 2);
    for (let i = 0; i < pos.count; i++) {
      uvs[i * 2] = (pos.getX(i) + w / 2) / w;
      uvs[i * 2 + 1] = (pos.getY(i) + h / 2) / h;
    }
    faceGeom.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));

    const frontFace = new THREE.Mesh(faceGeom, faceMat);
    frontFace.position.z = 0.068;
    group.add(frontFace);

    const backFace = new THREE.Mesh(faceGeom, faceMat);
    backFace.rotation.y = Math.PI;
    backFace.position.z = -0.068;
    group.add(backFace);

    return group;
  }

  function buildCoin(radius, thickness, symbol, bgTop, bgBot) {
    const tex = createCoinTexture(symbol, bgTop, bgBot);
    const rimMat = new THREE.MeshStandardMaterial({
      color: 0xf59e0b,
      metalness: 0.9,
      roughness: 0.22
    });
    const capMat = new THREE.MeshStandardMaterial({
      map: tex,
      metalness: 0.72,
      roughness: 0.24
    });
    const geom = new THREE.CylinderGeometry(radius, radius, thickness, 28);
    const coin = new THREE.Mesh(geom, [rimMat, capMat, capMat]);
    coin.rotation.x = Math.PI / 2;
    return coin;
  }

  function createSafeRenderer(canvas, mobile) {
    try {
      const renderer = new THREE.WebGLRenderer({
        canvas: canvas,
        antialias: !mobile,
        alpha: true,
        powerPreference: mobile ? 'default' : 'high-performance'
      });
      const maxDpr = mobile ? 1.3 : 1.75;
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr));
      if ('outputColorSpace' in renderer && THREE.SRGBColorSpace) {
        renderer.outputColorSpace = THREE.SRGBColorSpace;
      } else if ('outputEncoding' in renderer && THREE.sRGBEncoding) {
        renderer.outputEncoding = THREE.sRGBEncoding;
      }
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 0.95;
      return renderer;
    } catch (e) {
      return null;
    }
  }

  /**
   * Full-screen Auth Page 3D Fintech World (Login & Register)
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

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(42, window.innerWidth / window.innerHeight, 0.1, 80);
    camera.position.set(0, 0.1, 8.2);

    // Studio Lighting (balanced luxury contrast)
    const ambient = new THREE.AmbientLight(0xffffff, 0.52);
    scene.add(ambient);

    const keyLight = new THREE.DirectionalLight(0xe0f2fe, 1.25);
    keyLight.position.set(5, 6, 7);
    scene.add(keyLight);

    const rimLight = new THREE.PointLight(accent === 'emerald' ? 0x10b981 : 0x3b82f6, 2.2, 22);
    rimLight.position.set(-5.5, 2.5, 4);
    scene.add(rimLight);

    const warmLight = new THREE.PointLight(0xf59e0b, 1.6, 20);
    warmLight.position.set(4.5, -3.5, 3);
    scene.add(warmLight);

    // Root Showcase Group (shifted left on desktop, centered top on mobile)
    const heroGroup = new THREE.Group();
    scene.add(heroGroup);

    // 1. Centerpiece 3D Neobank Card
    const card = buildNeobankCard(accent);
    card.rotation.set(0.14, -0.32, -0.06);
    heroGroup.add(card);

    // 2. Orbital Luminous Rings
    const ringMat1 = new THREE.MeshPhysicalMaterial({
      color: accent === 'emerald' ? 0x34d399 : 0x60a5fa,
      emissive: accent === 'emerald' ? 0x059669 : 0x1d4ed8,
      emissiveIntensity: 0.45,
      metalness: 0.5,
      roughness: 0.15,
      transparent: true,
      opacity: 0.72
    });
    const ring1 = new THREE.Mesh(new THREE.TorusGeometry(2.35, 0.032, 12, mobile ? 48 : 80), ringMat1);
    ring1.rotation.set(1.18, 0.35, 0);
    heroGroup.add(ring1);

    const ringMat2 = new THREE.MeshPhysicalMaterial({
      color: 0x38bdf8,
      emissive: 0x0284c7,
      emissiveIntensity: 0.35,
      metalness: 0.6,
      roughness: 0.2,
      transparent: true,
      opacity: 0.48
    });
    const ring2 = new THREE.Mesh(new THREE.TorusGeometry(2.85, 0.018, 10, mobile ? 44 : 72), ringMat2);
    ring2.rotation.set(-0.92, -0.4, 0.3);
    heroGroup.add(ring2);

    // 3. Orbiting 3D Metallic Gold Coins
    const coin1 = buildCoin(0.46, 0.1, '$', '#fef08a', '#f59e0b');
    coin1.position.set(1.95, 1.35, 0.7);
    heroGroup.add(coin1);

    const coin2 = buildCoin(0.36, 0.085, '€', '#a7f3d0', '#10b981');
    coin2.position.set(-2.05, -1.1, 0.85);
    heroGroup.add(coin2);

    const coin3 = buildCoin(0.3, 0.075, 'S', '#bae6fd', '#0ea5e9');
    coin3.position.set(1.55, -1.45, -0.5);
    heroGroup.add(coin3);

    // 4. 3D Rising Crystal Financial Bars
    const barsGroup = new THREE.Group();
    const barHeights = [0.55, 0.9, 0.72, 1.25, 1.62];
    const barColors = [0x3b82f6, 0x0ea5e9, 0x6366f1, 0x10b981, 0x34d399];
    const bars = [];
    barHeights.forEach((bh, idx) => {
      const mat = new THREE.MeshPhysicalMaterial({
        color: barColors[idx],
        emissive: barColors[idx],
        emissiveIntensity: 0.22,
        metalness: 0.2,
        roughness: 0.15,
        transparent: true,
        opacity: 0.82
      });
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(0.24, bh, 0.24), mat);
      mesh.position.set(-1.95 + idx * 0.34, -1.6 + bh / 2, -1.15);
      mesh.userData.baseY = mesh.position.y;
      mesh.userData.phase = idx * 0.65;
      barsGroup.add(mesh);
      bars.push(mesh);
    });
    heroGroup.add(barsGroup);

    // 5. Floating Faceted Crystal Gem
    const gemMat = new THREE.MeshPhysicalMaterial({
      color: accent === 'emerald' ? 0x6ee7b7 : 0x93c5fd,
      emissive: accent === 'emerald' ? 0x059669 : 0x2563eb,
      emissiveIntensity: 0.3,
      metalness: 0.25,
      roughness: 0.08,
      transparent: true,
      opacity: 0.88
    });
    const gem = new THREE.Mesh(new THREE.OctahedronGeometry(0.36, 0), gemMat);
    gem.position.set(-1.85, 1.48, 0.4);
    heroGroup.add(gem);

    // 6. Subtle Floating Starlight Particles
    const pCount = mobile ? 55 : 130;
    const pPositions = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pPositions[i * 3] = (Math.random() - 0.5) * 16;
      pPositions[i * 3 + 1] = (Math.random() - 0.5) * 10;
      pPositions[i * 3 + 2] = (Math.random() - 0.5) * 8 - 1.5;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pPositions, 3));
    const pMat = new THREE.PointsMaterial({
      size: mobile ? 0.14 : 0.12,
      map: createSoftDotTexture(),
      transparent: true,
      opacity: 0.65,
      depthWrite: false,
      blending: THREE.AdditiveBlending
    });
    const particles = new THREE.Points(pGeom, pMat);
    scene.add(particles);

    // Responsive Layout Positioning
    function applyLayout() {
      const w = window.innerWidth;
      const h = window.innerHeight;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h, false);

      if (w >= 992) {
        // Desktop split layout: float 3D masterpiece cleanly in upper-left showcase stage above text
        heroGroup.position.set(-2.15, 1.05, -0.4);
        heroGroup.scale.setScalar(w >= 1280 ? 0.76 : 0.68);
      } else {
        // Mobile layout: center elegantly behind & above the glass auth card
        heroGroup.position.set(0, 1.75, -1.3);
        heroGroup.scale.setScalar(0.68);
      }
    }
    applyLayout();

    let resizeTimer = null;
    window.addEventListener('resize', () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(applyLayout, 120);
    }, { passive: true });

    // Smooth Mouse Parallax (desktop)
    const pointer = { x: 0, y: 0, tx: 0, ty: 0 };
    if (!mobile) {
      window.addEventListener('pointermove', (e) => {
        pointer.tx = (e.clientX / window.innerWidth - 0.5) * 2;
        pointer.ty = (e.clientY / window.innerHeight - 0.5) * 2;
      }, { passive: true });
    }

    // Theme adaptation
    function applyTheme(theme) {
      const dark = theme === 'dark';
      ambient.intensity = dark ? 0.52 : 0.92;
      keyLight.intensity = dark ? 1.25 : 1.45;
      pMat.opacity = dark ? 0.62 : 0.28;
      pMat.blending = dark ? THREE.AdditiveBlending : THREE.NormalBlending;
    }
    applyTheme(document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light');

    // Animation loop with FPS governor & visibility pause
    let rafId = null;
    let clockTime = 0;
    let lastTs = performance.now();
    let frameTimes = [];
    let fpsCapped = false;
    let reduced = isReducedMotion();

    function renderFrame(dt) {
      clockTime += dt;
      pointer.x += (pointer.tx - pointer.x) * 0.05;
      pointer.y += (pointer.ty - pointer.y) * 0.05;

      // Centerpiece card smooth levitation + gentle tilt
      card.position.y = Math.sin(clockTime * 1.15) * 0.18;
      card.rotation.y = -0.3 + Math.sin(clockTime * 0.55) * 0.24 + pointer.x * 0.25;
      card.rotation.x = 0.14 + Math.cos(clockTime * 0.7) * 0.08 + pointer.y * 0.16;

      // Rings graceful orbit
      ring1.rotation.z = clockTime * 0.22;
      ring1.rotation.x = 1.18 + Math.sin(clockTime * 0.4) * 0.08;
      ring2.rotation.z = -clockTime * 0.16;

      // Coins spin & float
      coin1.rotation.z = clockTime * 0.95;
      coin1.position.y = 1.35 + Math.sin(clockTime * 1.4) * 0.22;

      coin2.rotation.z = -clockTime * 0.8;
      coin2.position.y = -1.1 + Math.cos(clockTime * 1.25) * 0.18;

      coin3.rotation.z = clockTime * 1.1;
      coin3.position.y = -1.45 + Math.sin(clockTime * 1.6 + 1.2) * 0.16;

      // Crystal bars gentle breathing
      for (let i = 0; i < bars.length; i++) {
        const b = bars[i];
        b.position.y = b.userData.baseY + Math.sin(clockTime * 1.5 + b.userData.phase) * 0.08;
      }

      // Gem spin
      gem.rotation.y = clockTime * 0.9;
      gem.rotation.x = clockTime * 0.45;
      gem.position.y = 1.48 + Math.cos(clockTime * 1.3) * 0.16;

      // Subtle particle drift
      particles.rotation.y = clockTime * 0.03 + pointer.x * 0.05;
      particles.rotation.x = pointer.y * 0.03;

      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (Finance3D._paused || document.hidden || reduced) {
        rafId = null;
        return;
      }
      const rawDt = (ts - lastTs) / 1000;
      if (fpsCapped && rawDt < 0.033) {
        rafId = requestAnimationFrame(tick);
        return;
      }
      lastTs = ts;
      const dt = Math.min(rawDt, 0.05);

      // FPS watchdog: if device consistently drops below 26fps, step down DPR & cap at 30fps
      if (!fpsCapped && rawDt > 0) {
        frameTimes.push(rawDt);
        if (frameTimes.length >= 30) {
          const avg = frameTimes.reduce((a, b) => a + b, 0) / frameTimes.length;
          if (avg > 0.04) {
            renderer.setPixelRatio(1);
            fpsCapped = true;
          }
          frameTimes = [];
        }
      }

      renderFrame(dt);
      rafId = requestAnimationFrame(tick);
    }

    // Render initial crisp frame immediately
    renderFrame(0.016);
    if (!reduced && !Finance3D._paused) {
      rafId = requestAnimationFrame(tick);
    }

    const instance = {
      applyTheme,
      resume: function () {
        reduced = false;
        if (!rafId && !document.hidden && !Finance3D._paused) {
          lastTs = performance.now();
          rafId = requestAnimationFrame(tick);
        }
      },
      pause: function () {
        if (rafId) {
          cancelAnimationFrame(rafId);
          rafId = null;
        }
      }
    };

    document.addEventListener('visibilitychange', () => {
      if (document.hidden) instance.pause();
      else if (!Finance3D._paused && !reduced) instance.resume();
    });

    canvas.addEventListener('webglcontextlost', (e) => {
      e.preventDefault();
      instance.pause();
    });

    Finance3D._instances.push(instance);
    return instance;
  };

  /**
   * Lightweight 3D Accent inside Dashboard Hero Balance Card (auto-pauses off-screen)
   */
  Finance3D.initHeroScene = function (canvasId) {
    if (typeof THREE === 'undefined') return null;
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;

    const parent = canvas.parentElement;
    if (!parent) return null;

    const mobile = isMobileDevice();
    const renderer = createSafeRenderer(canvas, mobile);
    if (!renderer) return null;

    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(40, 2, 0.1, 40);
    camera.position.set(0, 0, 5.4);

    const ambient = new THREE.AmbientLight(0xffffff, 1.0);
    scene.add(ambient);
    const dirLight = new THREE.DirectionalLight(0xe0f2fe, 2.0);
    dirLight.position.set(4, 5, 6);
    scene.add(dirLight);
    const glowLight = new THREE.PointLight(0x34d399, 2.8, 14);
    glowLight.position.set(-2, 1.5, 3);
    scene.add(glowLight);

    const group = new THREE.Group();
    scene.add(group);

    // Glowing orbital ring
    const ring = new THREE.Mesh(
      new THREE.TorusGeometry(1.32, 0.035, 10, mobile ? 36 : 60),
      new THREE.MeshPhysicalMaterial({
        color: 0x38bdf8,
        emissive: 0x0284c7,
        emissiveIntensity: 0.5,
        metalness: 0.6,
        roughness: 0.18,
        transparent: true,
        opacity: 0.72
      })
    );
    ring.rotation.set(1.1, 0.35, 0);
    group.add(ring);

    // Floating 3D Gold Coin
    const coin = buildCoin(0.55, 0.11, '$', '#fef08a', '#f59e0b');
    group.add(coin);

    // Faceted emerald gem
    const gem = new THREE.Mesh(
      new THREE.OctahedronGeometry(0.26, 0),
      new THREE.MeshPhysicalMaterial({
        color: 0x34d399,
        emissive: 0x059669,
        emissiveIntensity: 0.4,
        metalness: 0.3,
        roughness: 0.1,
        transparent: true,
        opacity: 0.9
      })
    );
    gem.position.set(-1.35, 0.75, 0.4);
    group.add(gem);

    // Subtle background particles
    const pCount = mobile ? 20 : 42;
    const pos = new Float32Array(pCount * 3);
    for (let i = 0; i < pCount; i++) {
      pos[i * 3] = (Math.random() - 0.5) * 9;
      pos[i * 3 + 1] = (Math.random() - 0.5) * 4;
      pos[i * 3 + 2] = (Math.random() - 0.5) * 3 - 1;
    }
    const pGeom = new THREE.BufferGeometry();
    pGeom.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    const pts = new THREE.Points(pGeom, new THREE.PointsMaterial({
      size: 0.11,
      map: createSoftDotTexture(),
      transparent: true,
      opacity: 0.55,
      depthWrite: false,
      blending: THREE.AdditiveBlending
    }));
    scene.add(pts);

    function resize() {
      const rect = parent.getBoundingClientRect();
      if (rect.width < 10 || rect.height < 10) return;
      camera.aspect = rect.width / rect.height;
      camera.updateProjectionMatrix();
      renderer.setSize(rect.width, rect.height, false);
      group.position.set(rect.width >= 640 ? 2.1 : 1.15, 0, 0);
      group.scale.setScalar(rect.width >= 640 ? 0.95 : 0.7);
    }
    resize();

    let resizeTimer = null;
    window.addEventListener('resize', () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(resize, 150);
    }, { passive: true });

    let visible = true;
    let rafId = null;
    let t = 0;
    let lastTs = performance.now();
    const reduced = isReducedMotion();

    function render(dt) {
      t += dt;
      coin.rotation.z = t * 0.75;
      coin.position.y = Math.sin(t * 1.4) * 0.14;
      ring.rotation.z = t * 0.25;
      gem.rotation.y = t * 0.9;
      gem.position.y = 0.75 + Math.cos(t * 1.3) * 0.12;
      pts.rotation.y = t * 0.04;
      renderer.render(scene, camera);
    }

    function tick(ts) {
      if (!visible || document.hidden || Finance3D._paused || reduced) {
        rafId = null;
        return;
      }
      const rawDt = (ts - lastTs) / 1000;
      if (rawDt < 0.028) {
        // Gentle ~36fps cap on dashboard background widget so scrolling/charts stay 100% silky
        rafId = requestAnimationFrame(tick);
        return;
      }
      lastTs = ts;
      render(Math.min(rawDt, 0.05));
      rafId = requestAnimationFrame(tick);
    }

    render(0.016);
    if (!reduced) rafId = requestAnimationFrame(tick);

    if ('IntersectionObserver' in window) {
      const io = new IntersectionObserver((entries) => {
        visible = entries[0] && entries[0].isIntersecting;
        if (visible && !rafId && !document.hidden && !Finance3D._paused && !reduced) {
          lastTs = performance.now();
          rafId = requestAnimationFrame(tick);
        }
      }, { threshold: 0.05 });
      io.observe(parent);
    }

    document.addEventListener('visibilitychange', () => {
      if (document.hidden && rafId) {
        cancelAnimationFrame(rafId);
        rafId = null;
      } else if (!document.hidden && visible && !rafId && !Finance3D._paused && !reduced) {
        lastTs = performance.now();
        rafId = requestAnimationFrame(tick);
      }
    });

    Finance3D._instances.push({
      applyTheme: function () {},
      resume: function () {
        if (visible && !rafId && !document.hidden) {
          lastTs = performance.now();
          rafId = requestAnimationFrame(tick);
        }
      },
      pause: function () {
        if (rafId) {
          cancelAnimationFrame(rafId);
          rafId = null;
        }
      }
    });
  };

  Finance3D.setTheme = function (theme) {
    Finance3D._theme = theme;
    Finance3D._instances.forEach((inst) => inst.applyTheme && inst.applyTheme(theme));
  };

  Finance3D.togglePause = function () {
    Finance3D._paused = !Finance3D._paused;
    Finance3D._instances.forEach((inst) => {
      if (Finance3D._paused) inst.pause();
      else inst.resume();
    });
    return Finance3D._paused;
  };

  global.Finance3D = Finance3D;
})(window);
