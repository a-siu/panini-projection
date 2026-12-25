# Panini Projection for Minecraft — Research and Design

Scope: client-side projection replacement for Minecraft Java **1.18 through 26.4.1** (the research was initially checked for 1.18–1.21.11 on 2026-12-24/25, with 26.x notes added from the version matrix and PaniniVision), across **Fabric, Quilt (via Fabric jars), Forge, and NeoForge**, implemented in Kotlin. Only the equations and interfaces needed to design a correct mod are recorded here; no mod source is included.

> Mapping caveat: concrete descriptors below come from Mojang/mappings.dev, Fabric Yarn mappings, and decompiled 1.21.1/1.21.11 sources. Mojang official names are used by Forge/NeoForge; Fabric Yarn renames classes. Always re-check the exact descriptor against the target version's mappings when creating a version-specific mixin.

---

## 1. Exact Panini projection math

### 1.1 Coordinates and the basic Pannini projection

Use camera space with **forward = −Z, right = +X, up = +Y**. A unit viewing direction has azimuth $\phi$ (from −Z toward +X) and altitude $\theta$:

$$
x=\sin\phi\cos\theta,\qquad
y=\sin\theta,\qquad
z=-\cos\phi\cos\theta .
$$

The Panini tangent plane has normalized coordinates $(h,v)$: $h$ right, $v$ up, with sphere radius/focal scale = 1. PanoTools' image convention has $v$ pointing *down* (its plane $y$ is negative upward); that is only a sign flip.

The **basic Pannini projection** (Sharpless/Postle, libpano13 `PaniniGeneral.c`, paper §4.1) is

$$
S(\phi)=\frac{d+1}{d+\cos\phi}
$$

$$
\boxed{\,h=S\sin\phi=\frac{(d+1)\sin\phi}{d+\cos\phi}\,}
\qquad
\boxed{\,v=S\tan\theta=\frac{(d+1)\tan\theta}{d+\cos\phi}\,}
$$

with parameter $d\ge 0$:

- $d=0$: rectilinear; $h=\tan\phi$, $v=\tan\theta$.
- $d=1$: standard cylindrical-stereographic Pannini; $h=2\tan(\phi/2)$.
- $d\to\infty$: cylindrical orthographic; $h\to\sin\phi$, $v\to\tan\theta$.

The paper's horizontal mapping is $P_d(\phi)=\sin\phi\,(d+1)/(d+\cos\phi)$. Several values of $d$ match familiar projections (Table 1 of the paper):

| Relation | $x/K$ |
|---|---|
| Rectilinear | $\tan\phi$ |
| Stereographic | $2\tan(\phi/2)$ |
| Orthographic | $\sin\phi$ |
| Cylindrical | $\phi$ |
| Pannini | $\sin\phi\,(D+1)/(D+\cos\phi)$ |

#### Legacy naming warning

The projection labeled merely "Panini" in libpano13 is **not** the standard Pannini; PanoTools Wiki says it is a variant with exaggerated vertical scale and should probably be removed. Use `PaniniGeneral` / "equirectangular Panini" (`d=1` default), or the equations above.

#### Hugin `Cmpr` parameter to `d`

libpano13's user-facing compression slider `H` (Cmpr, 0…150) maps nonlinearly to working `d` (`unscaleParams_panini_general` in `math.c`):

```
t = (150 - H) / 50;              // H=0 → 3, H=100 → 1, H=150 → 0
d = 1.5 / (t + 0.0001) - 1.5 / 3.0001;
```

Thus `H=0` → $d=0$ (rectilinear), `H=100` → $d\approx1$ (stereographic Pannini), `H=150` → $d\to\infty$ (orthographic).

### 1.2 Inverse mapping (plane → unit direction)

The exact inverse from `panini_general_toSphere` and paper eqs. (4)–(7):

Let

$$
k=\left(\frac{|h|}{d+1}\right)^2
$$

$$

\Delta=k^2 d^2-(k+1)(kd^2-1)=1+k(1-d^2).
$$

(If $\Delta<0$, the plane point is outside the feasible image.) Then

$$
\cos\phi=\frac{-kd+\sqrt{\Delta}}{k+1}
$$

$$
S^{-1}=\frac{d+\cos\phi}{d+1} \quad\text{(the reciprocal of } S\text{)}
$$

$$
\phi=\operatorname{atan2}(h,\;S\cos\phi)
\quad\Longleftrightarrow\quad
\phi=\operatorname{atan2}(S^{-1}h,\;\cos\phi)
$$

$$
\theta=\operatorname{atan2}(v,\;S)
=\operatorname{atan2}(S^{-1}v,\;1)
=\arctan(S^{-1}v)
$$

and then $x,y,z$ from §1.1. `atan2` is required (the paper explicitly recommends it) so the inverse stays accurate near $\cos\phi\approx\pm1$.

In one line, for `h,v` in plane units:

$$
\sin\phi=S^{-1}h,\qquad \cos\phi=\frac{-kd+\sqrt{\Delta}}{k+1},\qquad
\tan\theta=S^{-1}v.
$$

The theoretical maximum half horizontal FOV is (paper eq. 8)

$$
\phi_{\max}=
\begin{cases}
\arccos(-d), & d\le 1,\\
\arccos(-1/d), & d>1.
\end{cases}
$$

So $d=0$ gives 180° total horizontal theoretical limit, $d=1$ gives 360°, and $d>1$ shrinks back toward 180°. Real screen rectangles usually hit their edge far before this limit.

### 1.3 General Panini vertical squeeze (optional)

`PaniniGeneral` adds top/bottom squeeze parameters $q_{\text{top}},q_{\text{bottom}}\in[-1,1]$ chosen by the sign of $\theta$ (top for $\theta\ge0$). Let $q$ be the selected top/bottom value and let $v_0=S\tan\theta$ be the unsqueezed vertical coordinate.

- **Hard squeeze** ($q>0$, straightens transverse horizontal lines, only safe below 180°):
  $$
  v=v_0\left(1+q\left(\frac{1}{|\cos\phi|}-1\right)\right)
  =\left(S\tan\theta\right)\left(1-q+\frac{q}{|\cos\phi|}\right).
  $$
  Inverse: divide by $t=1-q+q/|\cos\phi|$:
  $$
  \tan\theta=\frac{S^{-1}v}{1-q+q/|\cos\phi|}.
  $$
- **Soft squeeze** ($q<0$; works for wider FOV, does not fully straighten lines):
  $$
  ss=\frac{2d}{d+1},\qquad
  v=v_0\left(1+ss\,q\left(\cos(0.92\phi)-1\right)\right).
  $$

The basic projection above has `T=B=0` and is what a Minecraft mod should ship as its default. Vertical compression should be treated as an optional advanced setting; it is not needed for the core vertical-lines-stay-straight guarantee (that comes from the cylindrical intermediate image).

### 1.4 Why vertical lines stay straight, and why Panini differs from rectilinear

Rectilinear projection preserves all straight 3D lines (projective map), but its angular magnification grows as $\sec^2\phi$ toward the edge, producing radial stretching/fisheye look at wide FOV. Panini instead applies horizontal compression $P_d(\phi)$ and a cylindrical intermediate scale $S(\phi)$.

- A vertical world line (a vertical pillar/wall edge) has constant horizontal offset $(X_0,Z_0)$ from the camera. Therefore its azimuth $\phi=\operatorname{atan2}(X_0,-Z_0)$ is constant for every point on the line. Since $h=S(\phi)\sin\phi$ depends only on $\phi$, its screen $x$ is constant, while the varying height changes $\theta$ and hence $v$. The image is a straight vertical line, and parallel world verticals remain parallel.
- Radial lines through the image/view center satisfy $\tan\theta=k\sin\phi$ for constant $k$, i.e. $v=S\tan\theta=kS\sin\phi=k h$, so they map to straight lines through the origin. This is the property that makes Panini look "perspective-like" while compressing the periphery.
- Transverse horizontal lines are generally curved (the Panini trade-off); the optional squeeze parameters reduce that curvature. At $d=0$ the mapping degenerates to rectilinear and horizontal lines remain straight.

Comparison of horizontal edge behavior at the same plane half-width $H_x$: rectilinear $h=\tan\phi$ requires $\phi=\arctan H_x$; Pannini $d=1$ solves $2\tan(\phi/2)=H_x$ and gives a larger azimuth for the same plane extent because $h$ grows slower than $\tan\phi$. Thus Panini can show a wider angular range with less edge stretching, at the cost of central magnification and curved horizontals.

---

## 2. Minecraft FOV, aspect ratio, near/far, and FOV scaling

### 2.1 Vanilla projection and screen convention

GameRenderer computes the world FOV through `getFov(camera, tickProgress, changingFov)`:

- `changingFov=true` for world rendering: the video-setting FOV slider (vertical FOV in degrees), multiplied by dynamic effects (sprinting/FOV multiplier, death, water/lava factor, zoom/panorama path).
- `changingFov=false` for the hand/HUD 3D projection: ignores the dynamic multiplier, using the base vertical FOV.

Minecraft's FOV setting is a **vertical** full-angle FOV $F$ in degrees. Define

$$
t_y=\tan(F/2) \quad\text{(radians: } F\pi/360\text{)},\qquad
A=\frac{W}{H},\qquad
t_x=A\,t_y.
$$

The vanilla projection matrix

```text
Matrix4f.perspective(F, A, near, far)
```

maps NDC $(x_{\rm ndc},y_{\rm ndc})\in[-1,1]^2$ to a camera ray with

$$
\frac{X}{-Z}=x_{\rm ndc}\,A t_y,\qquad
\frac{Y}{-Z}=y_{\rm ndc}\,t_y .
$$

At screen center the vertical half-angle is $F/2$; at the horizontal edge the half-angle is

$$
\phi_{\rm in}=\arctan(A t_y).
$$

Near/far do not affect the angular map; they only set clip-space depth. Observed values:

- `z_near = 0.05F` is hard-coded in `GameRenderer.getBasicProjectionMatrix`/`getProjectionMatrix` (1.21.1 and 1.21.11 sources).
- Far plane is `getFarPlaneDistance()` in 1.18–1.21.x (`viewDistance * 4.0F`, with `viewDistance = clampedViewDistance * 16` in 1.21.1), and in newer versions `getDepthFar()` (`max(renderDistance*4, cloudRange*16)` in the 1.21.11 source). 1.21.11's `getProjectionMatrix` still passes `0.05F` and `getDepthFar()`.

Any projection replacement must keep the same near/far in the source render. A FOV-scaled world projection changes only the x/y clip scale (`m00`, `m11`-equivalent), never the z/w rows.

Observed vanilla world matrix entries (JOML `perspective`): $m_{00}=1/t_x$, $m_{11}=1/t_y$, and the standard near/far depth rows. If a bob/hurt/nausea transform is applied to the projection matrix (see §2.4), scaling the final matrix's clip-x and clip-y rows uniformly by $s$ implements a FOV scale $1/s$ on both axes while preserving those transforms and depth.

### 2.2 Output screen → Panini plane → direction

Let the output Panini plane's half-extents be $H_x$ (right) and $V_y$ (up). Isotropic pixels require

$$
\frac{H_x}{V_y}=A.
$$

For each output NDC pixel:

$$
h=x_{\rm ndc}H_x,\qquad v=y_{\rm ndc}V_y
\quad\text{(flip image y if rendering into a GL texture convention).}
$$

Then use the inverse of §1.2 to obtain $(\phi,\theta)$, then the unit direction of §1.1.

Two useful choices of $(H_x,V_y)$:

#### A. Vertical-FOV-preserving ("expanded" Panini)

Set

$$
V_y=t_y,\qquad H_x=A t_y=t_x.
$$

Then the top-center output ray has $\theta=\arctan(V_y)=\arctan(t_y)=F/2$: the video FOV slider's vertical FOV is preserved at screen center. The output horizontal edge azimuth $\phi_e$ solves

$$
P_d(\phi_e)=\frac{(d+1)\sin\phi_e}{d+\cos\phi_e}=H_x=t_x.
$$

The output corner altitude is $\theta_c=\arctan(V_y/S(\phi_e))$.

This is the convention that genuinely widens the visible world horizontally relative to rectilinear: e.g. $F=70^\circ$, $A=16/9$, $d=1$ gives $t_y=0.7002$, $t_x=1.2448$, $\phi_{\rm in}=51.2^\circ$ rectilinear, but Panini edge $\phi_e=63.8^\circ$ (horizontal FOV 127.6° vs 102.4°). At $F=110^\circ$, $A=16/9$, $d=1$, $\phi_e=103.5^\circ>90^\circ$: **a single perspective source render cannot cover it** (see §2.3).

#### B. Horizontal-FOV-preserving / input-corner-fitted ("fit" Panini)

Keep the same horizontal FOV as the vanilla perspective source, $\phi_e=\phi_{\rm in}=\arctan(A t_y)$. Compute the Pannini fit scale at the source edge:

$$
\cos\phi_{\rm in}=\frac{1}{\sqrt{1+t_x^2}},\qquad
S(\phi_{\rm in})=\frac{d+1}{d+\cos\phi_{\rm in}},\qquad
\mathrm{fit}_{\rm in}=S(\phi_{\rm in})\cos\phi_{\rm in}
=\frac{(d+1)\cos\phi_{\rm in}}{d+\cos\phi_{\rm in}}.
$$

Set

$$
H_x=\mathrm{fit}_{\rm in}\,t_x,\qquad
V_y=\mathrm{fit}_{\rm in}\,t_y .
$$

Then $h(\phi_{\rm in})=\mathrm{fit}_{\rm in}\tan\phi_{\rm in}=H_x$, so the output edge azimuth remains $\phi_{\rm in}$ and the output corner direction equals the input perspective corner direction:

$$
\tan\theta_{\rm corner}
=\frac{V_y}{S(\phi_{\rm in})}
=\cos\phi_{\rm in}\,t_y .
$$

The center vertical half-angle becomes

$$
\theta_v=\arctan(\mathrm{fit}_{\rm in}\,t_y)<F/2.
$$

So this convention preserves the same field coverage and horizontal FOV as vanilla, with Panini compression moving the center larger and the periphery smaller. The FOV slider's vertical angle is no longer the Panini center vertical FOV; the effective center vertical FOV changes with aspect and $d$.

Examples, $A=16/9$, $d=1$:

| Configured vertical $F$ | $t_y$ | $\phi_{\rm in}$ (rectilinear half-H FOV) | Horizontal-preserving output center vertical FOV | Horizontal-preserving output horizontal FOV | Vertical-preserving output horizontal FOV | Vertical-preserving output center vertical FOV |
|---:|---:|---:|---:|---:|---:|---:|
| 70° | 0.7002 | 51.2° | 56.6° | 102.4° | 127.6° | 70° |
| 110° | 1.428 | 68.5° | 74.9° | 137.0° | 207° (infeasible from one perspective source) | 110° |

This matches the "FOV mismatch" note in the 360 FOV README: the vanilla slider is vertical FOV while Panini/warp shaders often reason about horizontal angular range, so the effective angular range varies with aspect ratio and projection.

### 2.3 Source perspective FOV and coverage derivation

A source perspective render must cover every direction that the output screen samples. For general output half-extents $(H_x,V_y)$ with $H_x=A V_y$:

1. Output edge azimuth $\phi_e$ solves $P_d(\phi_e)=H_x$.
2. At the edge, let $S_e=S(\phi_e)$, $\mathrm{fit}_e=S_e\cos\phi_e=(d+1)\cos\phi_e/(d+\cos\phi_e)$.
3. Source perspective half-height tangent $t_s$ and half-width tangent $A t_s$ must satisfy:
   - horizontal: $A t_s\ge\tan\phi_e$;
   - vertical at the corner: $\cos\phi_e\,t_s\ge\tan\theta_c=V_y/S_e$.
   Since $\tan\phi_e=H_x/\mathrm{fit}_e=A V_y/\mathrm{fit}_e$, both inequalities reduce to the same condition:

$$
\boxed{\,t_s\ge\frac{V_y}{\mathrm{fit}_e}\,}.
$$

The minimal source perspective has

$$
t_s=\frac{V_y}{\mathrm{fit}_e},\qquad
F_{\rm src}=2\arctan(t_s),\qquad
\text{source horizontal edge}=\arctan(A t_s)=\phi_e,
$$

and the source horizontal tangent has the same edge azimuth as the Panini output. This is exactly the "widened perspective FOV" for strategy (a).

Scaling relative to the vanilla projection for the same configured $F$:

$$
s=\frac{t_y}{t_s}=\frac{\mathrm{fit}_e\,t_y}{V_y}.
$$

Because $s\le1$ in the vertical-preserving case, scaling clip x/y by $s$ widens the FOV. The source projection can equivalently be built directly as `Matrix4f.perspective(F_src, A, near, far)`.

Important cases:

- **Vertical-preserving**: $V_y=t_y$; $\phi_e$ solves $P_d(\phi_e)=A t_y$; $t_s=t_y/\mathrm{fit}_e$; $s=\mathrm{fit}_e$. Source vertical FOV is wider than configured $F$.
  - $F=70^\circ,A=16/9,d=1$: $\phi_e=63.8^\circ$, $\mathrm{fit}_e=0.612$, $F_{\rm src}=2\arctan(0.7002/0.612)=97.7^\circ$.
  - If $\phi_e\ge90^\circ$ ($\cos\phi_e\le0$), $F_{\rm src}$ diverges and a single perspective view cannot represent rays behind the camera. A practical expanded mode must cap the output edge, e.g. choose $V_y=\min\!\left(t_y,\,P_d(\phi_{\rm cap})/A\right)$ with $\phi_{\rm cap}<90^\circ$ (78–85° is a reasonable range), then use the same formula. This lowers the output center vertical FOV once the cap is active.
- **Horizontal-preserving**: $V_y=\mathrm{fit}_{\rm in}t_y$, $\phi_e=\phi_{\rm in}$, $\mathrm{fit}_e=\mathrm{fit}_{\rm in}$; therefore $t_s=( \mathrm{fit}_{\rm in}t_y)/\mathrm{fit}_{\rm in}=t_y$, $F_{\rm src}=F$, and $s=1$. **No widened source render is required**, and the source perspective covers every target pixel (the target uses a subset of the source rectangle; source top/bottom center pixels may be unused).

The near/far planes are unchanged in both cases. At the near plane, the source perspective clips geometry against its own frustum; because source coverage is a superset (equality at corners for both choices), no target direction is near-clipped incorrectly by the warp. Depth buffer values, however, remain in source-perspective space after a color-only warp.

### 2.4 Interaction with bob, hurt tilt, nausea, and FOV effects

In the observed 1.21.1 and 1.21.11 flows, GameRenderer:

1. Computes the world projection (`getBasicProjectionMatrix`/`getProjectionMatrix` with `getFov(camera, f, true)`).
2. Multiplies/applies view bob (`bobView`) and hurt tilt (`bobHurt`) and optionally a nausea rotation/scale to that projection matrix (directly, or via a `PoseStack` in older versions).
3. Calls `loadProjectionMatrix(matrix)` (pre-1.21.6) or writes the projection into a GPU UBO (`levelProjectionMatrixBuffer.getBuffer(matrix4f)`) and calls `RenderSystem.setProjectionMatrix(..., PERSPECTIVE)` (1.21.6+).
4. Computes a separate culling projection: `getBasicProjectionMatrix(max(currentFov, optionFov))` in 1.21.1; `getProjectionMatrixForCulling(f1)` (which does `max(f1, options.fov())` then `getProjectionMatrix`) in 1.21.9–1.21.11. The culling matrix does not necessarily include the nausea/bob matrix; that is for `Frustum` coverage.

For a mod, obtain the same current FOV value for the shader extents (using the same `getFov` call or the configured option plus relevant multiplier). If the optional expanded mode is used, widen both the world render matrix and the culling matrix with the same scale; otherwise chunk culling will omit the extra peripheral world geometry.

---

## 3. Is true Panini representable by a 4×4 projection matrix?

**No** for $d\ne0$. The full Panini map is nonlinear and cannot be produced by changing a 4×4 matrix alone.

### Algebraic proof

A 4×4 homogeneous matrix maps camera-space point $(X,Y,Z,1)$ to clip coordinates whose numerators and denominator are **affine linear functions** of $X,Y,Z$. After perspective divide, screen coordinates are ratios of linear functions (a projective/rational-linear transformation). For a camera direction with forward $-Z$ and $R=\sqrt{X^2+Z^2}$:

$$
\sin\phi=\frac{X}{R},\qquad
\cos\phi=\frac{-Z}{R},
$$

so the Panini horizontal coordinate is

$$
h=\frac{(d+1)X}{dR-Z}
=\frac{(d+1)X}{d\sqrt{X^2+Z^2}-Z}.
$$

The denominator contains $\sqrt{X^2+Z^2}$, which is not affine in $X,Z$. Equivalently, $h(\phi)=\sin\phi(d+1)/(d+\cos\phi)$ has no rational-linear representation in $(X,Z)$ for $d\ne0$. At $d=0$, $h=X/(-Z)$ is exactly the projective rectilinear map. A 4×4 matrix can therefore only produce a projective transform of a rectilinear image (a non-uniform scale/crop/keystone but still straight-line-preserving); it cannot curve transverse lines or compress horizontal angles by Panini's law.

### Geometric counterexample

A straight horizontal world line at fixed height and depth—camera points $(X,Y_0,-Z_0)$ with $Z_0>0$ and varying $X$—has $R=\sqrt{X^2+Z_0^2}$. Under a projective 4×4 transform it would remain straight. Under Panini ($d\ne0$):

$$
h=\frac{(d+1)X}{dR+Z_0},\qquad
v=\frac{(d+1)Y_0}{dR+Z_0}.
$$

The ratio $v/h=Y_0/X$ is not constant as $X$ varies, and $v$ is not a linear function of $h$; the line curves. At $d=0$, $v=Y_0/Z_0$ constant—the line is straight, as expected.

### Consequence

Any correct implementation must either:

- warp a rendered perspective image with a nonlinear fullscreen shader; or
- evaluate a nonlinear projection per screen pixel (and handle geometry/tessellation/culling), not merely replace a matrix.

A "modified projection matrix only" strategy is therefore only an approximation to rectilinear scaling/cropping, not Panini.

---

## 4. Minecraft projection pipeline and version-by-version hooks

### 4.1 World vs HUD order (observed 1.21.1 Yarn source and 1.21.11 source)

**1.21.1 (Yarn names, same flow in official mappings):**

1. `GameRenderer.render(RenderTickCounter, boolean)` handles window focus, viewport, then calls `renderWorld(tickCounter)`.
2. `renderWorld`:
   - updates camera, computes `d = getFov(camera, f, true)`;
   - `matrix4f = getBasicProjectionMatrix(d)`, applies hurt tilt/bob/nausea;
   - `loadProjectionMatrix(matrix4f)` → `RenderSystem.setProjectionMatrix(matrix4f, VertexSorter.BY_DISTANCE)`;
   - `matrix4f2 = camera-rotation matrix`;
   - `worldRenderer.setupFrustum(cameraPos, matrix4f2, getBasicProjectionMatrix(max(d, options.fov)))`;
   - `worldRenderer.render(tickCounter, blockOutline, camera, gameRenderer, lightmap, matrix4f2, matrix4f)` renders sky, terrain, entities, block entities, translucent, particles, clouds, weather, block outline, debug chunk info; Fabulous compositing is handled inside the world renderer;
   - then renders hand via `renderHand(camera, f, matrix4f2)`, which sets its own projection from `getBasicProjectionMatrix(getFov(camera, tickDelta, false))` and clears depth;
   - `renderWorld` returns.
3. Back in `render`: `worldRenderer.drawEntityOutlinesFramebuffer()` draws the glowing-entity outline mask into the main target **after world and hand**; optional vanilla `PostEffectProcessor` renders (e.g. creeper/spider) over the frame; then `mainFramebuffer.beginWrite(true)`, clears depth, sets an orthographic projection (`setOrtho`, VertexSorter.BY_Z), and draws nausea overlay, floating item, in-game HUD, `ScreenEffectRenderer`, screens/overlays.

**1.21.11 (official names, from `GameRenderer.java`):**

1. `GameRenderer.renderLevel(DeltaTracker)` computes `f1 = getFov(mainCamera, f, true)`, `matrix4f = getProjectionMatrix(f1)`, applies `bobHurt`/`bobView`/nausea transforms, builds camera rotation `matrix4f1`, sets `RenderSystem.setProjectionMatrix(levelProjectionMatrixBuffer.getBuffer(matrix4f), ProjectionType.PERSPECTIVE)`.
2. It calls `LevelRenderer.renderLevel(resourcePool, deltaTracker, flag, mainCamera, matrix4f1, matrix4f, getProjectionMatrixForCulling(f1), gpubufferslice, vector4f, !flag1)`. Inside `LevelRenderer.renderLevel`, a `FrameGraphBuilder` adds and executes passes for clear, sky, main terrain/entities/block entities, translucent, particles, clouds, weather, transparency post chain, entity outline post chain, late debug (`addLateDebugPass`), and executes the graph. All main-target world output (including post chains) is complete when this method returns.
3. After it returns, GameRenderer sets `RenderSystem.setProjectionMatrix(hud3dProjectionMatrixBuffer.getBuffer(window.getWidth(), window.getHeight(), getFov(mainCamera, f, false)), ProjectionType.PERSPECTIVE)`, clears depth, renders screen effects and hand via `renderItemInHand(f, flag2, matrix4f1)`, then processes GUI state / overlays.

In both generations, **the clean post-process point is immediately after the world renderer returns and before the hand/GUI projection and clear-depth step**. That keeps the hand and all 2D GUI ortho output unaffected.

### 4.2 Projection API matrix across versions (official names; Yarn in parentheses)

| Family | Projection matrix type | `RenderSystem.setProjectionMatrix` | `GameRenderer` projection builder | `GameRenderer.renderLevel` / hand | `LevelRenderer` (Yarn `WorldRenderer`) |
|---|---|---|---|---|---|
| 1.18.0–1.19.2 | Official/Forge: `com.mojang.math.Matrix4f`; Yarn: `net.minecraft.util.math.Matrix4f` (class_1159) | `(Matrix4f)V` (`RenderSystem.setProjectionMatrix(Matrix4f)`) | official and Yarn `getBasicProjectionMatrix(double fov): Matrix4f`; `getProjectionMatrix(double)` appears in official mappings; `loadProjectionMatrix(Matrix4f)` | `renderLevel(float, long, PoseStack)` / Yarn `renderWorld(F,J,MatrixStack)`; `renderItemInHand(PoseStack, Camera, float)` / Yarn `renderHand(MatrixStack, Camera, float)` | official `LevelRenderer` (Yarn `WorldRenderer`); `setupFrustum`, `renderLevel`, `renderSky`, `renderClouds`, `renderWeather`; class renamed only by Yarn, not by Forge |
| 1.19.3–1.19.4 | `org.joml.Matrix4f` (JOML switch) | `(Matrix4f)V` | `getBasicProjectionMatrix(double)`, `loadProjectionMatrix(Matrix4f)`, `getFov(Camera,float,boolean)`, `getDepthFar()` | `renderLevel(float,long,PoseStack)`; hand same as above | same official `LevelRenderer`; Frustum uses JOML `FrustumIntersection`/`Matrix4f` |
| 1.20.1–1.21.1 | `org.joml.Matrix4f` | `(Matrix4f, VertexSorting)V` (Yarn `VertexSorter`; official `com.mojang.blaze3d.vertex.VertexSorting`) | `getBasicProjectionMatrix(double)`; `loadProjectionMatrix(Matrix4f)`; `getFov`; `getFarPlaneDistance()` in 1.20.1+ | 1.21.1 official `renderLevel(DeltaTracker)` / Yarn `renderWorld(RenderTickCounter)`; official hand `renderItemInHand(Camera, float, Matrix4f)` / Yarn `renderHand(Camera, float, Matrix4f)` (1.19.2–1.20.4 hand was PoseStack/Camera/float) | 1.21.1 world renderer internally uses `FrameGraphBuilder`; Yarn `WorldRenderer.render` creates and executes it; official `LevelRenderer.renderLevel` |
| 1.21.2–1.21.5 | `org.joml.Matrix4f` | `(Matrix4f, ProjectionType)V` (`com.mojang.blaze3d.ProjectionType`) | `getBasicProjectionMatrix(float)` and `getProjectionMatrix(float)` (1.21.4 verified; float switch starts no later than 1.21.4) | `renderLevel(DeltaTracker)`; hand `renderItemInHand(float, boolean, Matrix4f)` from 1.21.6 changes (1.21.4 hand still `renderItemInHand(Camera, float, Matrix4f)`) | FrameGraph-based world rendering; official `LevelRenderer.renderLevel` |
| 1.21.6–1.21.8 | `org.joml.Matrix4f` for matrix creation, but RenderSystem stores UBO | `(GpuBufferSlice, ProjectionType)V`; projection is read from a GPU buffer (`RenderSystem.getProjectionMatrixBuffer()` added) | `getBasicProjectionMatrix(float)`, `getProjectionMatrix(float)`, `loadProjectionMatrix` not used in 1.21.11 flow; level/hud projection buffers in GameRenderer | `renderLevel(DeltaTracker)`; `renderHand(float, boolean, Matrix4f)` / official `renderItemInHand(float, boolean, Matrix4f)` | FrameGraph; world projection UBO slice passed through `PerspectiveProjectionMatrixBuffer.getBuffer(Matrix4f)` |
| 1.21.9–1.21.11 | UBO slice (`GpuBufferSlice`) | `(GpuBufferSlice, ProjectionType)V` | `getProjectionMatrix(float)`, `getBasicProjectionMatrix(float)`, `getProjectionMatrixForCulling(float)` (added 1.21.9); `getDepthFar`; `levelProjectionMatrixBuffer` / `hud3dProjectionMatrixBuffer` | `renderLevel(DeltaTracker)`; `getProjectionMatrixForCulling(f1)` passed to `LevelRenderer.renderLevel`; HUD3D buffer uses `getFov(camera, f, false)`; `renderItemInHand(float, boolean, Matrix4f)` | `LevelRenderer.renderLevel(...)` creates/executes FrameGraph; entity outline target imported into FrameGraph; all world passes complete on return |
| Post-1.21.11 / 26.x | native Mojang names in 26.3+; new `GameRenderState` / `render3dHud` flow observed in PaniniVision reference | UBO buffers (`GpuBufferSlice`) | reference mod hooks `GameRenderer.render3dHud()` (HEAD) after `LevelRenderer.render()` and before hand/GUI | `GameRenderer.render3dHud`; hand rendered in new flow | outside the strict 1.21.x contract; verify per 26.x target |

**Fabric vs Forge naming:** Forge/NeoForge run on Mojang official names; the class/method names above are directly applicable. Fabric Yarn equivalents:

- `net.minecraft.client.renderer.GameRenderer` → `net.minecraft.client.render.GameRenderer`.
- `net.minecraft.client.renderer.LevelRenderer` → `net.minecraft.client.render.WorldRenderer` (source file `WorldRenderer.java` in 1.21.1 Yarn).
- `net.minecraft.client.renderer.Frustum` → `net.minecraft.client.render.Frustum`.
- `PoseStack` (official) → `MatrixStack` (Yarn; class_4587).
- `DeltaTracker` (official) → `RenderTickCounter` (Yarn; class_9779).
- `GameRenderer.renderLevel` → Yarn `renderWorld` (1.21.1 mapping `renderWorld(RenderTickCounter)`; older `renderWorld(F,J,MatrixStack)`).
- `GameRenderer.renderItemInHand` → Yarn `renderHand` (older `renderHand(MatrixStack,Camera,float)`; 1.21.1 `renderHand(Camera,float,Matrix4f)`).
- `VertexSorting` (official) → `VertexSorter` (Yarn).
- `getFov`, `getBasicProjectionMatrix`, `loadProjectionMatrix`, `getDepthFar`, `getFarPlaneDistance` retain the same names in Yarn 1.21.1 mappings; Yarn 1.21.1 does not expose a separate `getProjectionMatrix` in its decompiled class, so use `getBasicProjectionMatrix` or the actual target mapping for Fabric.

### 4.3 Frustum / culling

`Frustum` is built from a position/rotation matrix and a projection matrix (`Frustum(Matrix4f positionMatrix, Matrix4f projectionMatrix)`), using JOML `FrustumIntersection`; it tests world AABBs. `LevelRenderer` builds/uses it in `setupFrustum` / `prepareCullFrustum` / `captureFrustum`. In 1.21.1, `GameRenderer.renderWorld` passes `getBasicProjectionMatrix(max(currentFov, options.fov))` to `worldRenderer.setupFrustum`; in 1.21.11, `GameRenderer` passes `getProjectionMatrixForCulling(f1)` into `LevelRenderer.renderLevel`.

- **Horizontal-preserving Panini** does not change the rendered world's direction coverage relative to the vanilla source frustum: every output pixel's ray is inside the vanilla perspective frustum. A vanilla-perspective frustum remains complete and correct; no extra culling change is needed.
- **Vertical-preserving widened Panini** renders source coverage wider than vanilla. The world render projection and the culling projection must both be widened (same source FOV / same clip-x/y scale $s$), and the culling FOV must be computed from the widened current FOV (and for 1.21.1 `max(widenedFov, optionFov)` semantics; for 1.21.9+ override `getProjectionMatrixForCulling` accordingly). Otherwise chunks/sections visible in the Panini periphery are culled and disappear.
- A genuinely nonlinear frustum for the Panini view is not representable by JOML `FrustumIntersection` (convex planes); the source-perspective widened frustum is the practical conservative bound.

### 4.4 Core shader programs and uniforms

Core shaders are under `assets/minecraft/shaders/core/`. Names visible in 1.21.1 GameRenderer program fields include:

- `position`, `position_color`, `position_tex`, `position_tex_color`, `particle`, `position_color_lightmap`, `position_color_tex_lightmap`;
- `rendertype_solid`, `rendertype_cutout_mipped`, `rendertype_cutout`, `rendertype_translucent`, `rendertype_entity_glint`, `rendertype_entity_glint_direct`, `rendertype_text`, `rendertype_text_see_through`, `rendertype_lightning`, `rendertype_tripwire`, `rendertype_end_portal`, `rendertype_end_gateway`, `rendertype_lines`, `rendertype_crumbling`, `rendertype_translucent_moving_block`, `rendertype_armor_cutout_no_cull`, `rendertype_entity_solid`, `rendertype_entity_cutout`, `rendertype_entity_cutout_no_cull`, `rendertype_entity_cutout_no_cull_z_offset`, `rendertype_item_entity_translucent_cull`, `rendertype_entity_translucent_cull`, `rendertype_entity_translucent`, `rendertype_entity_smooth_cutout`, `rendertype_beacon_beam`, `rendertype_entity_decal`, `rendertype_entity_no_outline`, `rendertype_entity_shadow`, `rendertype_entity_alpha`, `rendertype_eyes`, `rendertype_energy_swirl`, `rendertype_leash`, `rendertype_water_mask`, `rendertype_outline`, `rendertype_armor_glint`, `rendertype_armor_entity_glint`, `rendertype_glint_translucent`, `rendertype_glint`, `rendertype_glint_direct`, `rendertype_text_intensity`, `rendertype_text_intensity_see_through`, `rendertype_entity_translucent_emissive`, `rendertype_breeze_wind`, `rendertype_clouds`, `rendertype_text_background`, `rendertype_text_background_see_through`, `rendertype_gui`, `rendertype_gui_overlay`, `rendertype_gui_text_highlight`, `rendertype_gui_ghost_recipe_overlay`;
- post/blit programs: `blit_screen` etc.

Before the UBO transition, core vertex shaders transform vertices using projection and model-view uniforms (`ProjMat`, `ModelViewMat`, positions). In 1.21.11, `RenderSystem.bindDefaultUniforms(RenderPass)` binds:

```text
Projection  ← getProjectionMatrixBuffer()  (GpuBufferSlice, mat4 UBO)
Fog, Globals, Lighting ...
```

and core shaders consume the `Projection` UBO (confirmed in 1.21.11 `RenderSystem.java`; `PerspectiveProjectionMatrixBuffer` writes a `mat4` via `Std140Builder`). Model/view transforms live separately; `Projection` is the only per-frame projection uniform that could be replaced by a matrix-based hook, reinforcing that a matrix alone cannot make Panini.

---

## 5. Feasible implementation strategies compared

### (a) Fullscreen post-process warp of the world framebuffer (recommended)

Render the world normally into the main framebuffer (or an optional supersampled offscreen target), then run a fullscreen fragment shader that maps each output screen pixel through the inverse Panini map to a source perspective UV and samples the world color. Restore/protect HUD and hand rendering so they are never sampled through this shader.

Two exact variants, from §2.2–§2.3:

1. **Horizontal-preserving ("fit") default**
   - Source world projection: **unchanged vanilla perspective** ($F_{\rm src}=F$, $A$, near/far unchanged).
   - Output plane extents: $H_x=\mathrm{fit}_{\rm in}t_x$, $V_y=\mathrm{fit}_{\rm in}t_y$, with $\mathrm{fit}_{\rm in}=S(\phi_{\rm in})\cos\phi_{\rm in}$, $\phi_{\rm in}=\arctan(A t_y)$.
   - Source UV for output NDC $(x,y)$:
     - $h=xH_x$, $v=yV_y$;
     - invert Panini (k, Δ, cosφ, S, φ, θ);
     - source perspective NDC:
       $$
       x_s=\frac{\tan\phi}{A t_y},\qquad
       y_s=\frac{\tan\theta}{\cos\phi\,t_y};
       $$
       (for $|h|$ within the output edge, $\cos\phi>0$; no behind-camera rays arise because $\phi_e=\phi_{\rm in}<90^\circ$ for all finite vanilla FOV).
     - `uv = (x_s*0.5+0.5, y_s*0.5+0.5)` (flip y to OpenGL texture convention if needed).
   - No culling/projection widening changes; hand/HUD untouched. Safe across all aspect ratios and FOV values; handles 110° slider and ultrawide because $\phi_{\rm in}$ stays below 90° for finite vertical FOV (e.g. 110° at 16:9 gives 68.5°). The cost is that configured vertical FOV at center shrinks by $\arctan(\mathrm{fit}_{\rm in}t_y)$ and the FOV slider no longer means vertical FOV at center; this is the known Panini/vertical-slider mismatch.
2. **Vertical-preserving ("expanded") optional**
   - Source world projection: widened projection with $V_y=t_y$, $\phi_e$ solving $P_d(\phi_e)=A t_y$, $t_s=t_y/\mathrm{fit}_e$, $F_{\rm src}=2\arctan(t_s)$, source clip x/y scaled by $s=\mathrm{fit}_e$ relative to vanilla; keep near/far.
   - Output plane extents $H_x=A t_y=t_x$, $V_y=t_y$; source UV:
     $$
     x_s=\frac{\tan\phi}{A t_s},\qquad
     y_s=\frac{\tan\theta}{\cos\phi\,t_s}.
     $$
   - Preserves configured vertical FOV at center, shows a wider horizontal world; requires widening the **culling projection** too.
   - Hard limit: a single perspective source cannot cover $\phi_e\ge90^\circ$ (e.g. 110° vertical at 16:9, $d=1$ → 103.5°). For this mode cap $\phi_e\le\phi_{\rm cap}<90^\circ$ by setting $V_y=\min(t_y,\,P_d(\phi_{\rm cap})/A)$ and accept a lower center vertical FOV when capped; or fall back to variant 1.
   - Supersampling/quality >100% is much more important here because the source FOV is larger and peripheral coverage would otherwise lose detail.

Trade-offs of (a):

- **HUD unaffected**: warp only the world color before hand and GUI. 2D HUD, crosshair, hotbar, screens, and screen overlays use the ortho GUI projection and are untouched. Hand uses its own `hud3d`/`getFov(...,false)` projection and depth clear; leave it after the warp.
- **World-embedded UI/effects**: block outline and world particles/clouds/weather are rendered by the world pass and get warped consistently. The vanilla entity-outline pass in 1.18–1.21.5 is drawn **after** hand and after `renderWorld` returns; if the warp is inserted at `renderHand` HEAD/`renderWorld` TAIL, glowing entity outlines are composited unwarped → visibly misaligned. Either draw/warp the outline mask inside the warp composite, move outline extraction before the warp, or hook after outline draw with the hand separated. In 1.21.11 the entity outline target is part of `LevelRenderer`'s FrameGraph, so it is already in `main` when `renderLevel` returns; warp at the world-return point handles it naturally.
- **Vanilla post effects** (creeper/spider/etc.) in older versions are rendered after world/hand over the main target; warping the world before hand means they operate on the warped main image. Their depth demands, if any, need the warp/depth strategy below.
- **Frustum culling**: unchanged vanilla frustum for variant 1; must widen for variant 2 (else missing peripheral chunks). True non-convex Panini frustum is not available through JOML `Frustum`.
- **Shader packs (Iris/OptiFine/Canvas/etc.)**: not guaranteed. Shader packs replace/supplement the pipeline, shadows, composite/final passes, and core shaders; a generic post-world mixin can run before the pack's final output and be overwritten or fed non-perspective intermediates. Existing mods either claim partial support (PaniniVision README) or list shader compatibility as untested (360 FOV README). A robust product should integrate with Iris/OptiFine post stages or disable the Panini pass when a shader pack is active; never promise universal pack compatibility from the vanilla mixin alone.
- **Performance**: the warp itself is one fullscreen pass (cheap relative to world rendering). Variant 1 requires no extra world geometry but needs an offscreen/ping-pong target if you cannot sample and write `main` simultaneously (or a PostChain two-pass `panini → temp → blit → main`). Variant 2 increases visible chunks/entities/fragment work due to wider FOV and needs higher source resolution for equivalent detail. Supersampling (e.g. 1.5–2×) multiplies world fragment cost and VRAM.
- **Edge clipping / resolution loss**: warp is resampling. Because Panini magnifies center and compresses periphery, a fixed-resolution source loses high-frequency detail near edges (minification aliasing) and becomes soft in the center (magnification). Bilinear sampling is usable at 1× but not ideal; 2× supersampling with a box/multi-tap resolve is better. Variant 2's widened source has larger angular extent and therefore worse pixel density unless rendered at higher resolution. Near/far clipping is handled in source perspective; near/far values need no change.
- **Depth**: color-only warp leaves the main depth buffer in source-perspective coordinates, inconsistent with warped colors. Any later pass that samples depth (some post chains, occlusion/hand interaction, outlines/depth-based effects) will be wrong unless it runs before the warp or the depth is warped too (sample source depth using the same UV and write `gl_FragDepth` into an aligned target). Hand rendering clears depth in 1.21.1/1.21.11 before drawing, so hand is safe; if separate world and hand targets are used, composite explicitly. A depth warp also costs an extra fullscreen pass and needs a depth-capable target.
- **Screenshots/panorama/zoom**: screenshot readers that capture main target after world but before the warp will miss Panini; `panoramicScreenshotParameters`/panorama mode (`getFov=90`) should bypass or use a cube capture. Dynamic zoom and FOV effects require the shader extents and `getFov` to update together each frame.

### (b) Per-vertex nonlinear transform in core vertex shaders

Replace/edit all core vertex shaders (or inject a nonlinear clip transform after `ProjMat * ModelViewMat * Position`). Problems:

- Core vertex shaders run per **vertex**, while Panini is nonlinear in screen angle; large terrain quads/block faces have long straight edges. Between vertices, the GPU interpolates clip-space coordinates linearly, producing straight chords instead of Panini-curved line images. Exact output requires tessellation/subdivision of every triangle/quad, which Minecraft does not do and would massively increase vertex count.
- All ~40+ core render-type shaders and their program handles must be patched/replaced, and resource packs/shaders/mods that override `assets/minecraft/shaders/core/*` will conflict or bypass the modification. 1.21.6+ moved projection into a UBO; overriding `Projection` through `RenderSystem.bindDefaultUniforms` cannot express a nonlinear map.
- Culling would not match; clip-space nonlinear transforms can break guard-band/near/far assumptions and vertex sorting; shader packs replace core shaders.
- CPU vertex-buffer pre-transform (transforming each vertex nonlinearly in `VertexConsumer`/`BufferBuilder`) would require camera-space coordinates, break batching/shared buffers, and still suffer tessellation artifacts; impractical.
- Verdict: not realistic for exact Panini across versions.

### (c) Modify the projection matrix only

As proven in §3, a 4×4 matrix describes a projective (straight-line-preserving) map; Panini is non-projective for $d\ne0$. Matrix scaling can change FOV/aspect/center crop or keystone, but cannot compress horizontal angles by $P_d$ or curve transverse lines. Any matrix-only implementation is merely a wider rectilinear projection and does not satisfy the Panini requirement. Only the *source* perspective pass of strategy (a) uses a matrix; the Panini step itself must be a nonlinear shader.

### (d) Other mixin/interception hooks

- Hooking `GameRenderer.getProjectionMatrix`/`getBasicProjectionMatrix` or `RenderSystem.setProjectionMatrix` only gives a 4×4 matrix (§3). Useful for strategy (a) variant 2's widened source, not for Panini itself.
- Hooking `Minecraft.render` after `GameRenderer.render` is too late: HUD is already drawn, so warping there warps GUI text/hotbar and is unacceptable.
- Replacing core fragment shaders would require rendering world primitives with a custom projection per fragment; the rasterizer still clips in source clip space and there is no per-fragment Panini ray setup in existing core pipelines; shader packs bypass.
- CPU reprojection of the framebuffer (readback + CPU warp) is technically possible but too slow and resolution-limited.
- Multi-view/cubemap capture (360 FOV reference) handles >180° projections and avoids the single-perspective singularity, but requires multiple world passes and a more complex capture graph; overkill for a single-screen Panini up to the cap. Could be a later feature for FOV >180°/full 360°.

### Recommendation

**Adopt strategy (a), fullscreen post-process warp, with horizontal-preserving fit as the default single-pass mode and an optional vertical-preserving widened-source mode for users who want the configured vertical FOV preserved at center.** Rationale:

- It is exact Panini from the libpano13 equations, including inverse mapping.
- Default variant requires **no projection-widening hack and no culling override** across 1.18–1.21.11 (and the 26.x targets): source is vanilla perspective, target is a subset of source directions, and vanilla frustum culling already covers all visible geometry. It works at every FOV/aspect ratio without hitting the single-perspective $>90^\circ$ singularity.
- HUD/hand stay untouched by inserting the pass at the world-return point before HUD3D projection/hand/GUI.
- Optional vertical-preserving mode can be implemented with the same shader math plus projection/culling widening and a $\phi_{\rm cap}$ guard/fallback to fit mode; document that it cannot exceed 180° from one capture.
- Keep the shader parameterized by `(d, Hx, Vy, t_s, A)` or derive from source projection extents; update them each frame from the same current world FOV used to set the source projection. If source matrix has bob/nausea transforms, the FOV/aspect extents still come from `getFov(..., true)` and aspect ratio, not by decomposing the transformed matrix.

---

## 6. Existing open-source projects (reference only; do not copy)

| Project | License | Platform / versions checked | Approach | Notes |
|---|---|---|---|---|
| **Panini Vision** — `Staflorn/PaniniVision`, Modrinth `paninivision` | MIT | Fabric, Minecraft 26.3 (checked; newer than strict 1.21.x scope) | Post-effect (`PostChain`: `panini` pass → temp target → `blit` back to `main`) applied at `@At("HEAD")` of `GameRenderer.render3dHud()` after world `LevelRenderer.render` and before hand/GUI. Shader `panini.fsh` derives source extents from projection FOV/aspect; computes `fitScale = edgeScale*cosLonEdge` (horizontal-preserving) and `paniniPlane = ndc * sourceExtent * fitScale`; solver uses same k/Δ/cosφ/S linear math. `PaniniConfig` params include `d` clamp 0..1, source extents, vertical compression mix, camera zoom; bilinear sampling with UV clamp. | README says implementation studied Sodium Extra's Panini approach independently and claims third-party shader support; claims are reference only. Mixins/accessors: `AccessorPostChain`, `AccessorPostPass`, `PaniniGameRendererMixin`, `PaniniCameraMixin`, `PaniniFirstPersonHandsMixin`. Java, not Kotlin. |
| **Sodium Extra** (CaffeineMC) Panini feature | (repo API not available during this check) | Sodium Extra versions; referenced as prior art | Panini option known in community; PaniniVision README explicitly credits studying its implementation. Existing implementations use offscreen/world post-processing and fit-scale math; verify upstream source/license directly before reuse. | Do not copy; noted for architectural precedent. |
| **360 FOV** — `xpncvr/360-fov`, Modrinth `360-fov` | AGPL-3.0-or-later | Fabric, 1.21.1, 1.21.11, 26.x (Modrinth versions checked) | Captures surrounding world into up to 6 views (six-face cubemap or 1–3 perspective strips) and blends projections in one shader pass: Rectilinear → Panini/stereographic hybrid → Fisheye → Mercator → Equirectangular by FOV thresholds. Shader has `panini_inverse`: `k=x²/(d+1)²`, `dscr=k²d²-(k+1)(kd²-1)`, `clon=(-kd+√dscr)/(k+1)`, `S=(d+1)/(d+clon)`, `lon=atan(x,S*clon)`, `lat=atan(y,S)` — matches paper equations (note their `S` is the forward scale and `clon` is cosφ; compare `atan(x, S*clon)` with eq. 6). Config `paniniD` default 1.0, range 0–2; 0 rectilinear, 1 standard, higher squeezes edges. | AGPL-3.0-or-later: strong copyleft; reference only. Math credited to Flex FOV (`shaunlebron/flex-fov`) fork of MC-Render360 (`18107/MC-Render360`); legacy Flex FOV only worked Windows/1.11.2; 360 FOV supports up to 400° FOV and wraps above 360°. Notes FOV mismatch and untested shader/billboard edge cases. |
| **Panini Projection** — Modrinth shader `panini-projection` | MPL-2.0 | Iris/OptiFine shader pack; game versions 1.9 to 1.21.11 (metadata) | Post-processing shader pack, not a mod; warps game post-process for wider peripheral vision with less center shrink. | Not a multiplatform mod reference; MPL-2.0 file-level copyleft. |
| **Panini Projection** — Modrinth resource pack `paniniprojection` | GPL-3.0-or-later | Minecraft resource pack; 26.3 snapshot file checked | Core-shader/post-process pack described as warping the game into Panini projection. | License GPL-3.0-or-later; not a mod; reference only. |
| **Flex FOV / MC-Render360** — `shaunlebron/flex-fov` (README fetched), `18107/MC-Render360` (cited upstream) | Flex FOV license not fetched/looked up; verify before use | Historical Forge experiment | Original FOV 0–360 projection blend (standard → Panini → Mercator/equirect); 360 FOV lineage. | Do not copy; math lineage only. |

No Kotlin Panini projection mod with multi-loader support was found in the Modrinth/GitHub searches performed; PaniniVision is Java/Minecraft 26.3, 360 FOV is Java/Fabric, and the Modrinth Panini shader/resource projects are packs, not cross-loader mods.

---

## 7. Kotlin mod support per loader and version family

Java requirements: 1.18.x needs Java 17; 1.20.5+ needs Java 21; 26.x needs Java 25. Kotlin stdlib compiled for JVM 8+ is fine; Kotlin JVM target must match or be below the target Java toolchain.

| Loader / version | Official Kotlin support | Versions verified (Modrinth API/GitHub) | License | Dependency model / stdlib | Mixin feasibility |
|---|---|---|---|---|---|
| **Fabric** 1.18–1.21.11 (also 26.x) | **Fabric Language Kotlin (FLK)** — `net.fabricmc:fabric-language-kotlin` | Current `1.14.4+kotlin.2.5.0` game versions 1.14 … 1.21.11, 26.1–26.4.1; older lines cover 1.18.x/1.19.x/1.20.x/1.21.x; Modrinth project `fabric-language-kotlin` | Apache-2.0 | Standard: add FLK as `modImplementation` compile dep and declare `depends` on `fabric-language-kotlin` in `fabric.mod.json` (or require it as an installed library mod). FLK supplies language adapter + Kotlin stdlib. Alternative: Java entrypoint + `include`/JiJ `kotlin-stdlib` to avoid requiring FLK; Kotlin top-level/`object` entrypoints rely on FLK's adapter, so use a public-constructor class/Java loader entrypoint if avoiding FLK. | FLK supports Kotlin entrypoint objects. Prefer tiny Java `@Mixin` classes; Kotlin mixins are not reliably supported by Sponge Mixin's annotation processor/kapt/refmap pipeline. |
| **Quilt** 1.19–1.21.1 | **Quilt Kotlin Libraries (QKL)** — `QuiltMC/quilt-kotlin-libraries`, Modrinth `qkl`; Quilt Loader also loads Fabric mods incl. FLK | QKL: 1.19/1.19.1/1.19.2 (0.1.2, 1.0.x), 1.19.3 (1.1.x), 1.19.4 (2.0.x), 1.20–1.20.1 (2.1.x), 1.20.2 (3.0.0), 1.20.4 (4.0.0), 1.21 (5.0.0); QKL tags bundle `flk` (e.g. 5.0.0+kt.2.0.21+flk.1.12.3). Modrinth metadata shows no 1.18 or 1.21.1 entry. | Apache-2.0 | QKL is a wrapper/API provider + FLK bundles. For 1.18.x and 1.21.1+ where QKL is absent, use Quilt Loader with Fabric Language Kotlin (Fabric mod compatibility) or Java entrypoint + JiJ stdlib. Same FLK dependency/JiJ caveats as Fabric. | QKL wraps QSL/Minecraft, not a guaranteed Kotlin mixin refmap solution. Keep mixins Java; QKL does not remove mapping/refmap needs. |
| **Forge** 1.18.2–1.20.4 | **Kotlin for Forge (KFF)** — `thedarkcolour/KotlinForForge`, Modrinth `kotlin-for-forge` | KFF 4.12.0/4.13.0 support 1.19.3–1.20.4 on loaders `forge,neoforge`; KFF releases also exist for earlier 1.18.2/1.19.x lines (verify exact artifact per minor). KFF 5.13.0 supports 1.20.6–1.21.8 on `forge,neoforge`. | LGPL-2.1-only | KFF provides Kotlin language loader + Kotlin stdlib. Add KFF as compile/runtime library dependency; its Modrinth `-all` jars include Kotlin. Alternative: pure Java `@Mod` entrypoint + Forge/NeoForge JarJar containing `kotlin-stdlib` if no KFF installed; avoid double-bundling stdlib when KFF is present. | Forge 1.18+ environment ships Mixin (Sponge Mixin) with ForgeGradle setup. Tiny Java mixin classes are recommended; Kotlin AP/kapt is not a reliable refmap path. |
| **Forge** 1.20.6–1.21.8 | KFF 5.x (`5.13.0`, also 5.11–5.12) supports 1.20.6–1.21.8 with `forge,neoforge` | Modrinth: 5.13.0 game versions 1.20.6, 1.21, 1.21.1–1.21.8, loaders forge/neoforge | LGPL-2.1-only | Same KFF model. For 1.21.9+ use NeoForge unless a Forge KFF release is verified: KFF 6.0.0 metadata tags forge+neoforge for 1.21.9–1.21.11, but KFF README/changelog says Forge support not yet implemented and 6.6.0 is NeoForge-only — do not assume Forge 1.21.9+ KFF. | Java mixins; Forge's Mixin AP/ForgeGradle handles refmaps. |
| **NeoForge** 1.20.2–1.21.11 (+26.x) | **Kotlin for Forge / Kotlin for NeoForge** (KFF is the maintained adapter; no separate "neo kotlin" required) | KFF 4.12/4.13 for 1.20.2–1.20.4 (forge,neoforge); KFF 5.x for 1.20.6–1.21.8 (forge,neoforge); KFF 6.x (`6.0.0`–`6.6.0`) for 1.21.9–1.21.11 and 26.1–26.4, loaders `neoforge` (6.6.0; some 6.0–6.1 tags list forge+neoforge but README limits Forge support). | LGPL-2.1-only | Same KFF model; NeoForge Gradle + JarJar alternative for stdlib with Java entrypoint. | NeoForge 1.20.2+ includes Mixin; use Java mixins + Kotlin helpers. `@Mod` Kotlin entrypoints work through KFF; verify KFF major matching NeoForge minor (1.20.2-1.21.8 vs 1.21.9+). |
| **Alternative** | KotlinLangForge (Modrinth `kotlin-lang-forge`) exists as another Forge/NeoForge language adapter (2.21.1-k2.5.0-3.1+neoforge, etc.) | Modrinth search only | License not fetched; check before using | Not needed if KFF matches target versions. | Not evaluated. |

> **Implementation note (2026-12-25):** current targets extend through 26.4.1. Fabric 26.x uses Loom 1.20.2 / Gradle 9.9.4 / JDK 25; Forge 26.x uses ForgeGradle 7 / Gradle 9.3.0 / JDK 25; NeoForge 26.x uses MDG 2.0.151 / JDK 25. Forge 1.18–1.20.4 use ForgeGradle 6 JarJar-bundled `kotlin-stdlib`; Forge 1.20.6–1.21.8 use KFF 5.x, Forge 1.21.9–1.21.11 declare KFF 6.0.0, and Forge 26.1–26.3 declare KFF 6.4.0; Forge 26.4–26.4.1 use JarJar-bundled `kotlin-stdlib` with `META-INF/jarjar/metadata.json`. The research caution about Forge 1.21.9+ KFF support remains open; in-client runtime verification of those targets is pending. See `README.md` and `docs/contracts.md` for the implemented matrix.

### 7.1 Can Kotlin stdlib be Jar-in-Jar instead of a hard adapter dependency?

**Yes in principle, with caveats:**

- All three loader ecosystems support nested jars (Fabric/Quilt Loom `include`/Jar-in-Jar, Forge/NeoForge `jarJar` / JarJar). Bundling `kotlin-stdlib` with a **Java entrypoint/mod class** that calls Kotlin code gives a Kotlin implementation without forcing users to install a language-adapter mod. Include only needed Kotlin artifacts (`kotlin-stdlib`; add `kotlin-reflect` only if used) and avoid duplicate stdlib when FLK/KFF/QKL is also present (runtime multiple-stdlib conflicts or classloader duplicates).
- **But** the language-adapter mods (FLK/KFF/QKL) provide more than stdlib: Kotlin `object`/top-level entrypoint instantiation and loader-specific Kotlin lifecycle helpers. Java entrypoints or Kotlin classes with public no-arg constructors implementing the loader's `ClientModInitializer`/`@Mod` interface can be loaded without an adapter if stdlib is on the mod classpath. Verify per loader/target that nested-jar stdlib is loaded before entrypoint classes and that JiJ nested jars are accepted for your MC/loader version (Fabric/Forge JiJ support changed across versions).
- Using FLK/KFF/QKL as a dependency is the low-risk, community-standard path; bundling stdlib with JiJ is a valid alternative if avoiding a visible library dependency is important. KFF is LGPL-2.1-only, so bundling KFF itself has license/relink obligations; bundling only Apache-2.0 Kotlin stdlib is simpler.
- Kotlin stdlib itself is Apache-2.0; Kotlin 2.x targets JVM 8+, including Java 17/21/25 toolchains.

### 7.2 Mixin from Kotlin vs Java

- Sponge Mixin declarations are annotations processed at build time by Mixin's annotation processor to generate refmaps / validate target mappings. That processor is Java-source-oriented; **kapt does not reliably run it for Kotlin mixins**, and Kotlin's property/object and synthetic members complicate `@Shadow`/`@Accessor` targets. Refmap/mapping failures are especially risky across obfuscated 1.18–1.21.x mappings and Forge/NeoForge official names.
- Kotlin-compiled `@Mixin` classes are just JVM classes and *may* work if mappings/refmaps are resolved by another mechanism (e.g. unobfuscated 26.x or hand-written configs), but this is not a dependable multi-version build strategy.
- **Recommended split:** put the small, version-specific mixin entry classes in Java (one per version family/mapping set), and delegate actual logic (math, config, render pass management, UBO writes, etc.) to shared Kotlin helper/objects via static `@JvmStatic` calls. Java mixins are tiny (inject a call to `PaniniRenderer.tryWarp(ci)`), easy to keep mapped per version, and avoid kapt/AP issues; Kotlin remains the bulk implementation language.
- Mixin runtime itself ships with Fabric Loader and Forge/NeoForge environments; no extra Mixin mod dependency is required (Fabric Loader bundles Sponge Mixin; Forge/NeoForge include Mixin). GLSL shader assets can be shipped by the mod/resource loader without Kotlin concerns.

---

## 8. Concrete mixin targets and descriptors by version family

These are the suggested targets. Descriptors are in official/Mojmap form (use Yarn equivalents for Fabric); verify against target mappings when adding a version module. `@Inject(...)` can call a Kotlin helper, or use `@Redirect`/`@ModifyArg` only for the optional widened mode.

### 8.1 Post-world warp hook (required for strategy (a))

| Family | Suggested target method | Official descriptor | Yarn equivalent (Fabric) | Injection point |
|---|---|---|---|---|
| 1.18–1.19.2 | `net.minecraft.client.renderer.GameRenderer.renderLevel` | `(FJLcom/mojang/blaze3d/vertex/PoseStack;)V` | `net.minecraft.client.render.GameRenderer.renderWorld` `(FJLnet/minecraft/class_4587;)V` | `@Inject(at=@At("INVOKE"), target="Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(...)", shift=AFTER)` or `TAIL` of `LevelRenderer.renderLevel`; run warp before hand. `renderHand` HEAD is an alternative only if hand is always enabled (not true when `renderHand` flag false). |
| 1.19.3–1.20.4 | `GameRenderer.renderLevel` | `(FJLcom/mojang/blaze3d/vertex/PoseStack;)V` | `renderWorld(F,J,MatrixStack)` | Same. |
| 1.21.1–1.21.5 | `GameRenderer.renderLevel` | `(Lnet/minecraft/client/DeltaTracker;)V` | `GameRenderer.renderWorld` `(Lnet/minecraft/client/render/RenderTickCounter;)V` | Hook immediately after the `LevelRenderer.renderLevel` call and before `renderItemInHand`/HUD projection. Avoid relying only on `renderItemInHand` HEAD because in older versions `renderHand` is gated by `renderHand` boolean. |
| 1.21.6–1.21.11 | `GameRenderer.renderLevel` | `(Lnet/minecraft/client/DeltaTracker;)V` | `renderWorld(RenderTickCounter)` | Same call site; `RenderSystem` uses GPU projection buffers. For 1.21.11 `LevelRenderer.renderLevel` executes the full frame graph before returning, so warp after it returns and before `hud3dProjectionMatrixBuffer.getBuffer(...)`/`renderItemInHand`. |
| 26.x (optional) | `GameRenderer.render3dHud` | verify target mapping (PaniniVision 26.3 reference hooks HEAD) | native Mojang names in 26.3+ | After `LevelRenderer.render`, before hand/GUI; verify per 26.x version. |

If injecting a fullscreen pass, wrap `RenderSystem.backupProjectionMatrix()` / `restoreProjectionMatrix()` (available 1.18+) or otherwise restore projection/model-view state so hand/GUI projection setup is not disturbed. Use the mod's own RenderTarget + `RenderPipelines`/PostChain/command encoder path appropriate to the version; in 1.21.6+ prefer a `PostChain`/`FrameGraph`/`CommandEncoder` path that creates a temporary color target and blits back to main, because `main` cannot be sampled while writing itself. In 1.21.11, `RenderSystem.getDevice().createCommandEncoder()` is the modern path; older versions use framebuffer/texture draw calls and `RenderSystem` shader programs.

### 8.2 Optional widened projection / culling hooks (vertical-preserving variant only)

| Family | Method / descriptor | Purpose / injection |
|---|---|---|
| 1.18–1.20.4 | `GameRenderer.getBasicProjectionMatrix(D)Lcom/mojang/math/Matrix4f;` (1.18–1.19.2) or `(D)Lorg/joml/Matrix4f;` (1.19.3+); Yarn `(D)Lnet/minecraft/util/math/Matrix4f;` / `(D)Lorg/joml/Matrix4f;` | Not a simple global return override: world render uses current FOV with bob/nausea; culling uses `max(d, options.fov)`. Better inject in `renderLevel`: `@ModifyVariable`/`@ModifyArg` on the world projection matrix or `@ModifyArg` at `RenderSystem.setProjectionMatrix`/`loadProjectionMatrix` call; separately modify `setupFrustum` argument (`getBasicProjectionMatrix(max(...))`). For 1.18–1.19.2 callback-inject return since `@ModifyReturnValue` did not exist; 1.19.3+ Mixin Extras `@ModifyReturnValue` only if available in loader Mixin version. |
| 1.19.3–1.21.1 | Same, with `RenderSystem.setProjectionMatrix(Matrix4f, VertexSorting)` target at GameRenderer's call | Widen world matrix by scaling its clip-x/y rows uniformly by $s=\mathrm{fit}_e$; widen culling matrix with the same source FOV. |
| 1.21.2–1.21.5 | `RenderSystem.setProjectionMatrix(org.joml.Matrix4f, ProjectionType)`; `GameRenderer.renderLevel` / `getProjectionMatrix(float)` | Widen matrix passed to `setProjectionMatrix` and the matrix used for `setupFrustum`/renderer call. |
| 1.21.6–1.21.8 | `RenderSystem.setProjectionMatrix(GpuBufferSlice, ProjectionType)`; `PerspectiveProjectionMatrixBuffer.getBuffer(Matrix4f)`; `GameRenderer.renderLevel` | Intercept `getBuffer(Matrix4f)` for the `"level"` buffer (or `renderLevel` call site) with widened matrix; do not alter `hud3d` `CachedPerspectiveProjectionMatrixBuffer` because hand uses `getFov(...,false)`. Widen the matrix passed to `LevelRenderer.renderLevel`/culling. |
| 1.21.9–1.21.11 | `GameRenderer.getProjectionMatrixForCulling(F)Lorg/joml/Matrix4f;`; `GameRenderer.renderLevel`; `PerspectiveProjectionMatrixBuffer.getBuffer(Matrix4f)` | 1.21.11 source: private `getProjectionMatrixForCulling(float)` calls `getProjectionMatrix(f)` with `f=max(f, options.fov)`. Inject RETURN or hook call site to widen; intercept `levelProjectionMatrixBuffer.getBuffer(matrix4f)` call in `renderLevel` via `@ModifyArg` or wrap `PerspectiveProjectionMatrixBuffer.getBuffer` so world projection is widened; keep `hud3dProjectionMatrixBuffer` untouched. |
| 1.21.6+ | `RenderSystem.getProjectionMatrixBuffer()Lcom/mojang/blaze3d/buffers/GpuBufferSlice;` / `RenderSystem.setProjectionMatrix(GpuBufferSlice, ProjectionType)` | Accessor only; useful for debug/state preservation, not for producing nonlinear Panini. |

Note on 1.21.11 source call: `perspectiveProjection.getBuffer(matrix4f)` then `RenderSystem.setProjectionMatrix(..., ProjectionType.PERSPECTIVE)`; the culling matrix `getProjectionMatrixForCulling(f1)` is passed separately into `LevelRenderer.renderLevel`. `renderItemInHand` uses the HUD3D buffer.

### 8.3 Core shader / uniform targets (not recommended for Panini)

- 1.18–1.21.5: core vertex shaders use `ProjMat`/`ModelViewMat` shader uniforms; replacing/injecting there is per-vertex only and breaks with resource packs/shader packs (§5b).
- 1.21.6–1.21.11: `RenderSystem.bindDefaultUniforms(Lcom/mojang/blaze3d/pipeline/RenderPass;)V` binds `Projection` from `getProjectionMatrixBuffer()`; `PerspectiveProjectionMatrixBuffer.getBuffer(Matrix4f)` writes a std140 mat4 UBO. Again only a linear 4×4 matrix can be supplied here; Panini must come from a custom fullscreen fragment pass.

### 8.4 Shader math for the fullscreen pass

Parameterize the fragment shader uniformly with either:

- `(d, sourceExtentX, sourceExtentY, fitScale)` where `sourceExtent=(A*t_y, t_y)` for the source projection and `fitScale` selects horizontal-preserving fit (as in PaniniVision's `panini.fsh`), or
- `(d, Hx, Vy, A, t_s)` directly computed on CPU from §2.2–§2.3.

For each fragment at normalized screen `ndc=texCoord*2-1` (with y convention chosen consistently):

```text
h = ndc.x * Hx
v = ndc.y * Vy
k = (abs(h) / (d+1))^2
Delta = 1 + k*(1 - d*d)
if (Delta < 0) output background / discard
cphi = (-k*d + sqrt(Delta)) / (k+1)
Sinv = (d + cphi) / (d + 1)
phi = atan2(Sinv * h, cphi)
theta = atan(Sinv * v)
sourceNdc.x = tan(phi) / (A * t_s)
sourceNdc.y = tan(theta) / (cphi * t_s)
uv = sourceNdc * 0.5 + 0.5
sample source texture (bilinear; optional multi-tap/supersample resolve)
```

Guard `cphi` near zero (`abs(phi)<~89°`) in single-perspective mode; guard `d+cosφ`/S denominators; clamp or discard outside source `[0,1]`. Equivalently, in the PaniniVision form, `fitScale = (d+1)*cosLonEdge/(d+cosLonEdge)` with `cosLonEdge=1/sqrt(1+sourceExtentX^2)` and `paniniPlane=ndc*sourceExtent*fitScale`; its `horizontalDivisor = S*cphi`, `verticalDivisor = S*cphi` (default vertical compression 0) yields the same horizontal-preserving mapping. `Sinv*h`/`Sinv*v` are the sine/tangent numerator values.

For optional hard/soft squeeze, compute $v'$ in the forward direction when deriving source-plane scale or apply the inverse squeeze division in the fragment shader as in §1.3; the default mod config keeps squeeze at zero.

---

## 9. Design pitfalls and compatibility checklist

1. **FOV source synchronization**: use the exact same world FOV (`getFov(camera,tick,true)`) and aspect ratio as the source render. Do not read FOV only from the option slider; death/water/sprint effects and zoom alter `getFov`. In 1.21.11 world matrix `getProjectionMatrix(f1)` uses `getFov(mainCamera, f, true)` and culling uses `getProjectionMatrixForCulling(f1)`; HUD3D uses `getFov(mainCamera, f, false)`.
2. **Aspect ratio**: use framebuffer width/height (not scaled window dimensions) for `A` and plane extents; resizing/scale factor changes require uniform/shader extents update and target resize.
3. **Framebuffer y direction**: Java NDC vs OpenGL texture UV; flip y consistently (`ndc.y = -(uv.y*2-1)` in a screenquad vs `texCoord*2-1` in Minecraft post shaders depends on their vertex shader). Verify visually for vertical flip.
4. **No sampling main while writing main**: use ping-pong target + blit (PaniniVision's two-pass PostChain) or framegraph intermediate. Preserve alpha/color format; Fabulous transparency is already composed in `main` by the world renderer in observed versions.
5. **State preservation**: save/restore `RenderSystem` projection buffer/type/model-view state, blend/depth/viewport, shader/program, and restore before hand. Do not leave depth test disabled.
6. **Entity outlines & post chains**: handle post-world outline composition (pre-1.21.6) and post-effect order explicitly; don't warp only world geometry while leaving an unwarped outline overlay. In 1.21.11, world entity outline is inside the FrameGraph; verify whether extra post chains run outside `LevelRenderer.renderLevel`.
7. **Screenshots / HUD hidden**: screenshot path may render without hand or capture at a different point; include the warp in screenshot render path or document. F1/hidden HUD may change `renderHand` gating in older versions; hooking the world return/call site rather than only `renderHand` avoids skipped warps.
8. **Shader packs**: detect Iris/OptiFine and either integrate or bypass; do not claim universal compatibility without per-pack testing.
9. **Panorama/title screen**: `renderingPanorama` forces FOV 90 and renders the panorama cube; skip world Panini or verify it still passes through normal world flow. Menu screenshot/panorama mode should remain unwarped/correct.
10. **Depth**: document that color-only warp invalidates depth; warp depth if downstream passes use it, or run depth-dependent passes before the warp. Keep near/far and source perspective clipping unchanged.
11. **High FOV / $|h|$ outside feasibility**: clamp to screen/feasible domain; for vertical-preserving >180° use cap/fallback; never evaluate `sqrt` of negative Δ.
12. **Resizing / quality**: bilinear minification aliasing at edges; optional supersampled source target (quality percentage) is a quality/perf trade-off; test ultrawide aspect ratios where $\phi_{\rm in}$ is larger.

---

## 10. Sources checked (URLs)

Primary math:

- T. K. Sharpless, B. Postle, D. M. German, *Pannini: A New Projection for Rendering Wide Angle Perspective Images* (2010), PDF: http://tksharpless.net/vedutismo/Pannini/panini.pdf — equations (1)–(10), parameter behavior, vertical compression, max FOV.
- PanoTools Wiki, *The General Panini Projection*: https://wiki.panotools.org/The_General_Panini_Projection (parameters Cmpr/Tops/Bots, behavior, history).
- PanoTools Wiki, *Panini*: https://wiki.panotools.org/Panini (legacy libpano13 "Panini" vs standard Pannini).
- PanoTools Wiki, *Lens Correction in PanoTools*: https://wiki.panotools.org/Lens_Correction_in_PanoTools (A2N distance parameter context).
- libpano13 reference implementation, `PaniniGeneral.c` / `PaniniGeneral.h`: https://raw.githubusercontent.com/GerHobbelt/libpano13/master/PaniniGeneral.c and `.../PaniniGeneral.h`; `math.c` `unscaleParams_panini_general`, `maxFOVs_panini_general`, `setup_panini_general`: https://raw.githubusercontent.com/GerHobbelt/libpano13/master/math.c.

Minecraft APIs / mappings / source:

- mappings.dev class pages (official, Yarn, intermediary mapping table): e.g. `https://mappings.dev/1.18.2/net/minecraft/client/renderer/GameRenderer.html`, `.../1.20.1/...`, `.../1.21.1/...`, `.../1.21.4/...`, `.../1.21.11/...`; `https://mappings.dev/<version>/com/mojang/blaze3d/systems/RenderSystem.html`; `https://mappings.dev/<version>/net/minecraft/client/renderer/LevelRenderer.html`.
- Fabric Yarn mappings (RAW): `https://raw.githubusercontent.com/FabricMC/yarn/1.18.2/mappings/net/minecraft/client/render/GameRenderer.mapping`, `1.19.4`, `1.20.1`, `1.21.1`; class entries for `class_1159` (`https://raw.githubusercontent.com/FabricMC/yarn/1.18.2/mappings/net/minecraft/util/math/Matrix4f.mapping`).
- Decompiled 1.21.1 (Yarn names) source: `https://raw.githubusercontent.com/Soumeh/1.21.1-Deobfuscated/main/minecraft/src/net/minecraft/client/render/GameRenderer.java`, `.../WorldRenderer.java`, `.../com/mojang/blaze3d/systems/RenderSystem.java`, `.../Frustum.java`; observed `renderWorld`, hand flow, projection, frame graph, outlines, HUD order.
- Decompiled 1.21.11 (official names) source: `https://raw.githubusercontent.com/dawalishi0396/mc-1.21.11-/main/main/java/net/minecraft/client/renderer/GameRenderer.java`, `.../LevelRenderer.java`, `.../com/mojang/blaze3d/systems/RenderSystem.java`, `.../PerspectiveProjectionMatrixBuffer.java`, `.../CachedPerspectiveProjectionMatrixBuffer.java`; observed UBO projection flow, FrameGraph, `renderItemInHand`, `getProjectionMatrixForCulling`, `RenderSystem.bindDefaultUniforms`.
- GitHub repo tree API was rate-limited during checking; local source reads above were used for 1.21.1/1.21.11.

Existing projects / Kotlin loaders:

- Panini Vision: https://github.com/Staflorn/PaniniVision ; Modrinth project API `https://api.modrinth.com/v2/project/paninivision` (README, `PaniniGameRendererMixin`, `PaniniProjectionClient`, `panini.fsh`, `panini.json`, `fabric.mod.json`, `LICENSE`, `build.gradle`, `gradle.properties` fetched).
- 360 FOV: https://github.com/xpncvr/360-fov ; Modrinth `https://modrinth.com/project/360-fov` and API `https://api.modrinth.com/v2/project/360-fov` (README, `LICENSE` AGPL-3.0-or-later, `fov360.fsh`; Modrinth versions 1.21.1/1.21.11/26.x fetched). Flex FOV: https://github.com/shaunlebron/flex-fov (README fetched); MC-Render360 cited by README: https://github.com/18107/MC-Render360.
- Panini Projection shader: Modrinth `https://modrinth.com/shader/panini-projection`, API `https://api.modrinth.com/v2/project/panini-projection` (MPL-2.0, iris/optifine, 2,623 downloads checked). Resource pack `paniniprojection`: API `https://api.modrinth.com/v2/project/paniniprojection` (GPL-3.0-or-later, 26.3 snapshot checked). Sodium Extra is credited in PaniniVision README; its repository was not reachable via the API during this check.
- Fabric Language Kotlin: https://github.com/FabricMC/fabric-language-kotlin ; Modrinth API `https://api.modrinth.com/v2/project/fabric-language-kotlin` and `/version` (Apache-2.0; `1.14.4+kotlin.2.5.0` game versions 1.14→26.4.1; README/Wiki usage). Fabric Wiki Kotlin: https://wiki.fabricmc.net/tutorial:kotlin.
- Kotlin for Forge: https://github.com/thedarkcolour/KotlinForForge ; Modrinth API `https://api.modrinth.com/v2/project/kotlin-for-forge` and `/version` (LGPL-2.1-only; 4.12/4.13 for 1.19.3–1.20.4; 5.x for 1.20.6–1.21.8; 6.x for 1.21.9–26.x; loader tags checked).
- Quilt Kotlin Libraries: https://github.com/QuiltMC/quilt-kotlin-libraries ; Modrinth API `https://api.modrinth.com/v2/project/qkl` and `/version` (Apache-2.0; versions 0.1.x–5.0.0 and game versions 1.19–1.21 checked; tags include `flk`).
- KotlinLangForge alternative: Modrinth `https://modrinth.com/mod/kotlin-lang-forge` (search metadata only; license not fetched).

Versions explicitly checked for this document: Minecraft 1.18.2, 1.19.2/1.19.3/1.19.4, 1.20.1/1.20.4, 1.20.6, 1.21.1, 1.21.4/1.21.5, 1.21.6/1.21.8, 1.21.9–1.21.11 (mappings.dev/Yarn/source; some signature details listed only where directly verified; 26.3 reference from PaniniVision). Kotlin support versions checked against Modrinth API and repository metadata summarized above.
