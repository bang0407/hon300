package com.bang.hon300;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.Random;

/**
 * 혼자서 300 — 엔진 없이 SurfaceView + Canvas 로만 만든 스틱맨 무쌍 액션.
 * 좌표계: 가상 높이 720 기준(화면 높이에 맞춰 스케일), 가로는 기기 비율에 따라 가변.
 */
public class GameView extends SurfaceView implements Runnable, SurfaceHolder.Callback {

    // ===== 상수 =====
    static final float VH = 720f, GY = 600f, WORLD = 2800f, G = 2600f;
    static final float PI = (float) Math.PI;
    static final int ST_TITLE = 0, ST_PLAY = 1, ST_CLEAR = 2, ST_OVER = 3, ST_ALL = 4;
    static final int[] STAGE_TOTAL = {30, 60, 100, 150, 220, 300};
    static final String[] STAGE_NAME = {"마을 어귀", "대나무 숲", "강변 다리", "산성 앞", "불타는 성문", "천수각"};

    static final int P_IDLE = 0, P_RUN = 1, P_AIR = 2, P_ATK = 3, P_AIRATK = 4, P_DASH = 5, P_SP = 6, P_HURT = 7, P_DEAD = 8;
    static final int E_WALK = 0, E_WIND = 1, E_ATK = 2, E_HURT = 3;
    static final int T_GRUNT = 0, T_FAST = 1, T_THROW = 2, T_HEAVY = 3, T_BOSS = 4;

    // 공격 타이밍 (콤보 1~3)
    static final float[] ATK_D = {0.30f, 0.30f, 0.46f};
    static final float[] ATK_A0 = {0.08f, 0.08f, 0.17f};
    static final float[] ATK_A1 = {0.17f, 0.17f, 0.28f};

    // 포즈: [몸기울기, 뒷팔위, 뒷팔아래(상대), 앞팔위, 앞팔아래(상대), 뒷다리위, 뒷다리아래(상대), 앞다리위, 앞다리아래(상대), 무기(상대)]
    static final float[] PO_IDLE = {0.12f, -0.35f, 0.9f, 0.5f, 1.0f, -0.3f, -0.25f, 0.4f, -0.35f, 0.9f};
    static final float[] PO_JUMP = {0.15f, -0.9f, 1.0f, 0.9f, 0.9f, 0.9f, -1.6f, -0.3f, -0.9f, 0.7f};
    static final float[] PO_FALL = {0.05f, -1.4f, 0.6f, 1.2f, 0.6f, 0.4f, -0.6f, -0.2f, -0.3f, 0.5f};
    static final float[][] PO_ATK_A = {
            {-0.1f, -0.5f, 0.9f, -1.3f, 0.7f, -0.4f, -0.2f, 0.45f, -0.4f, -1.7f},
            {0.35f, -0.8f, 0.9f, 0.3f, 0.2f, -0.6f, -0.2f, 0.7f, -0.7f, -0.9f},
            {-0.35f, -0.9f, 1.2f, 3.0f, 0.6f, -0.5f, -0.2f, 0.5f, -0.5f, 0.5f}};
    static final float[][] PO_ATK_B = {
            {0.45f, -1.0f, 0.6f, 1.8f, 0.1f, -0.7f, -0.1f, 0.8f, -0.6f, 0.15f},
            {-0.2f, -0.5f, 0.8f, 2.9f, 0.1f, -0.3f, -0.2f, 0.4f, -0.3f, 0.1f},
            {0.7f, -1.2f, 0.5f, 1.3f, 0.1f, -1.0f, -0.1f, 1.1f, -1.2f, 0.1f}};
    static final float[] PO_AIRATK = {0.3f, -1.5f, 0.3f, 1.57f, 0.0f, 0.9f, -1.8f, 0.6f, -1.6f, 0.0f};
    static final float[] PO_DASH = {0.8f, -1.2f, 0.4f, -1.0f, 0.4f, -1.0f, -0.4f, 1.0f, -1.2f, -1.3f};
    static final float[] PO_SP = {0.0f, -1.57f, 0.0f, 1.57f, 0.0f, -0.4f, -0.1f, 0.4f, -0.1f, 0.0f};
    static final float[] PO_HURT = {-0.5f, 2.2f, 0.6f, 1.8f, 0.7f, -0.5f, -0.3f, 0.3f, -0.5f, 0.6f};
    static final float[] PO_LIMP = {0.0f, 2.6f, 0.3f, 2.2f, 0.4f, 0.5f, -0.3f, -0.4f, -0.2f, 0.3f};

    // 색 (외곽선 없는 단색 플래시 감성)
    static final int C_SKY = 0xFFF4DCB4, C_SUN = 0xFFF7A54A, C_FAR = 0xFFE5B78C, C_MID = 0xFFC58B63,
            C_NEAR = 0xFF8E5A40, C_GROUND = 0xFF3A2A21, C_GTOP = 0xFF2A1E18, C_TEXT = 0xFF2B1D16;
    static final int C_PLAYER = 0xFF101010, C_SCARF = 0xFFD23A3A, C_BLADE = 0xFFF2F2F2;
    static final int[] E_COLOR = {0xFF5E2525, 0xFF23405E, 0xFF5E4C23, 0xFF2E2E2E, 0xFF000000};

    // ===== 시스템 =====
    private Thread thread;
    private volatile boolean running;
    private volatile boolean surfaceReady;
    private final SurfaceHolder holder;
    private final Object lock = new Object();
    private final Random rnd = new Random();
    private final SharedPreferences prefs;

    private float sc = 1f, vw = 1280f;
    private float time;

    // ===== 게임 상태 =====
    private int state = ST_TITLE;
    private float stateT;
    private int stage;
    private int total, killed, spawned, maxOn;
    private boolean bossSpawned, stageDone;
    private float doneWait;
    private float spawnT;
    private int combo, maxCombo, best;
    private float comboT, comboPop;
    private float hitStop, slowT, shake, flashT, redT;
    private String banner = "";
    private float bannerT;
    private float camX;

    // ===== 플레이어 =====
    private float px, py, pvx, pvy, pt, hp = 100, inv, sp, dashCd, prot, spTick, runPh;
    private int pdir = 1, pst = P_IDLE, atkN, atkId;
    private boolean queued, slashDone;
    private final float[] pose = new float[10];
    private final float[] tmpPose = new float[10];

    // ===== 입력 =====
    private boolean inL, inR, inAtk, inJump, inDash, inSp;
    private boolean edAtk, edJump, edDash, edSp, tap;

    // ===== 적 / 투사체 =====
    static class Enemy {
        float x, y, vx, vy, hp, maxHp, s, speed, range, off, wind, dmg, t, cd, flash, rot, spin, fade, animPh;
        int type, state, dir = 1, lastHit = -1, color, weapon;
        boolean dead, bounced, fired, boss;
        final float[] pose = new float[10];
    }

    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<float[]> stones = new ArrayList<>(); // x,y,vx,vy,rot

    // ===== 이펙트 풀 =====
    static final int PMAX = 800;
    private final float[] ptX = new float[PMAX], ptY = new float[PMAX], ptVX = new float[PMAX], ptVY = new float[PMAX],
            ptLife = new float[PMAX], ptMax = new float[PMAX], ptSize = new float[PMAX], ptVal = new float[PMAX];
    private final int[] ptColor = new int[PMAX], ptType = new int[PMAX];
    private int ptNext;

    static final int SMAX = 40;
    private final float[] slX = new float[SMAX], slY = new float[SMAX], slR = new float[SMAX], slA0 = new float[SMAX],
            slSw = new float[SMAX], slTh = new float[SMAX], slLife = new float[SMAX], slMax = new float[SMAX];
    private final int[] slCol = new int[SMAX];
    private int slNext;

    // ===== 그리기 =====
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Path farPath, midPath, nearPath;

    // 버튼 [x, y, r]
    private final float[] bL = new float[3], bR = new float[3], bAtk = new float[3], bJump = new float[3], bDash = new float[3], bSp = new float[3];

    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        prefs = ctx.getSharedPreferences("hon300", Context.MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        System.arraycopy(PO_IDLE, 0, pose, 0, 10);
    }

    // ================= 라이프사이클 =================
    public void resume() {
        running = true;
        thread = new Thread(this, "game");
        thread.start();
    }

    public void pause() {
        running = false;
        if (thread != null) {
            try { thread.join(); } catch (InterruptedException ignored) { }
        }
        synchronized (lock) { inL = inR = inAtk = inJump = inDash = inSp = false; }
    }

    @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; }

    @Override
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hgt) {
        synchronized (lock) {
            sc = hgt / VH;
            vw = w / sc;
            layoutButtons();
            buildBackground();
        }
        surfaceReady = true;
    }

    @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; }

    @Override
    public void run() {
        long last = System.nanoTime();
        while (running) {
            if (!surfaceReady || farPath == null) {
                try { Thread.sleep(16); } catch (InterruptedException ignored) { }
                last = System.nanoTime();
                continue;
            }
            long now = System.nanoTime();
            float dt = (now - last) / 1e9f;
            last = now;
            if (dt > 0.05f) dt = 0.05f;
            Canvas c = null;
            try {
                c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
                if (c == null) continue;
                synchronized (lock) {
                    update(dt);
                    render(c);
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) {
                    try { holder.unlockCanvasAndPost(c); } catch (Exception ignored) { }
                }
            }
        }
    }

    // ================= 입력 =================
    private void layoutButtons() {
        set(bL, 110, 615, 62);
        set(bR, 262, 615, 62);
        set(bAtk, vw - 125, 600, 80);
        set(bJump, vw - 275, 645, 54);
        set(bDash, vw - 115, 445, 50);
        set(bSp, vw - 262, 505, 50);
    }

    private static void set(float[] b, float x, float y, float r) { b[0] = x; b[1] = y; b[2] = r; }

    private static boolean inside(float[] b, float x, float y, float mul) {
        float dx = x - b[0], dy = y - b[1], r = b[2] * mul;
        return dx * dx + dy * dy < r * r;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        synchronized (lock) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) tap = true;
            int upIdx = (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) ? e.getActionIndex() : -1;
            boolean cancel = act == MotionEvent.ACTION_CANCEL;
            boolean l = false, r = false, a = false, j = false, d = false, s = false;
            if (!cancel) {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    if (i == upIdx) continue;
                    float x = e.getX(i) / sc, y = e.getY(i) / sc;
                    if (x < vw * 0.45f) {
                        if (y > 420) {
                            if (x < (bL[0] + bR[0]) * 0.5f) l = true; else r = true;
                        }
                    } else {
                        if (inside(bAtk, x, y, 1.25f)) a = true;
                        else if (inside(bJump, x, y, 1.3f)) j = true;
                        else if (inside(bDash, x, y, 1.3f)) d = true;
                        else if (inside(bSp, x, y, 1.3f)) s = true;
                    }
                }
            }
            if (a && !inAtk) edAtk = true;
            if (j && !inJump) edJump = true;
            if (d && !inDash) edDash = true;
            if (s && !inSp) edSp = true;
            inL = l; inR = r; inAtk = a; inJump = j; inDash = d; inSp = s;
        }
        return true;
    }

    // ================= 스테이지 =================
    private void startStage(int si, boolean fresh) {
        stage = si;
        enemies.clear();
        stones.clear();
        total = STAGE_TOTAL[si];
        killed = 0;
        spawned = 0;
        bossSpawned = false;
        stageDone = false;
        maxOn = 6 + si * 3;
        spawnT = 1.0f;
        px = WORLD / 2;
        py = GY;
        pvx = pvy = 0;
        pst = P_IDLE;
        prot = 0;
        inv = 1f;
        camX = px - vw / 2;
        combo = 0;
        if (fresh) { hp = 100; sp = 0; maxCombo = 0; }
        else hp = Math.min(100, hp + 40);
        banner = "STAGE " + (si + 1) + "  ·  " + STAGE_NAME[si];
        bannerT = 2.2f;
        state = ST_PLAY;
        stateT = 0;
        edAtk = edJump = edDash = edSp = false;
    }

    // ================= 업데이트 =================
    private void update(float rdt) {
        time += rdt;
        stateT += rdt;
        boolean tapped = tap;
        tap = false;

        if (state != ST_PLAY) {
            updateEnemies(rdt * 0.5f, false);
            updateFx(rdt);
            if (state == ST_OVER) updatePlayer(rdt * 0.5f);
            if (tapped && stateT > 0.7f) {
                if (state == ST_TITLE) startStage(0, true);
                else if (state == ST_CLEAR) startStage(stage + 1, false);
                else if (state == ST_OVER) startStage(stage, true);
                else if (state == ST_ALL) { state = ST_TITLE; stateT = 0; enemies.clear(); }
            }
            return;
        }

        float dt = rdt;
        if (hitStop > 0) { hitStop -= rdt; dt *= 0.06f; }
        if (slowT > 0) { slowT -= rdt; dt *= 0.3f; }

        updatePlayer(dt);
        updateEnemies(dt, true);
        updateStones(dt);
        if (!stageDone && pst != P_DEAD) spawn(dt);
        updateFx(dt);

        comboT -= dt;
        if (comboT <= 0) combo = 0;
        comboPop = Math.max(0, comboPop - rdt * 4);
        bannerT -= rdt;
        flashT -= rdt;
        redT -= rdt;
        shake *= (float) Math.exp(-rdt * 12);

        // 카메라
        float target = px - vw * 0.5f + pdir * 70;
        camX += (target - camX) * Math.min(1f, rdt * 6);
        float maxCam = Math.max(0, WORLD - vw);
        if (camX < 0) camX = 0;
        if (camX > maxCam) camX = maxCam;

        // 클리어 / 패배
        if (!stageDone && killed >= total) {
            stageDone = true;
            doneWait = 1.6f;
            slowT = 1.2f;
            flashT = 0.25f;
            banner = "전원 격파!";
            bannerT = 1.6f;
        }
        if (stageDone) {
            doneWait -= rdt;
            if (doneWait <= 0) {
                if (stage + 1 > best) { best = stage + 1; prefs.edit().putInt("best", best).apply(); }
                state = stage >= STAGE_TOTAL.length - 1 ? ST_ALL : ST_CLEAR;
                stateT = 0;
            }
        }
        if (pst == P_DEAD && pt > 1.4f) { state = ST_OVER; stateT = 0; }
    }

    private void updatePlayer(float dt) {
        boolean eA = edAtk, eJ = edJump, eD = edDash, eS = edSp;
        edAtk = edJump = edDash = edSp = false;
        pt += dt;
        inv -= dt;
        dashCd -= dt;
        boolean ground = py >= GY - 0.5f;

        switch (pst) {
            case P_DEAD:
                pvx *= Math.max(0, 1 - dt * 4);
                break;
            case P_HURT:
                if (pt > 0.3f) pst = ground ? P_IDLE : P_AIR;
                break;
            case P_DASH: {
                pvx = pdir * 1150;
                pvy = 0;
                hitBox(px - 45, px + 45, py - 110, py, 8, pdir * 160, -260, false);
                if (rnd.nextFloat() < 0.8f)
                    addParticle(0, px - pdir * 30, py - 20 - rnd.nextFloat() * 90, -pdir * 900, 0, 0.18f, 3, C_PLAYER, 0);
                if (pt > 0.2f) { pst = ground ? P_IDLE : P_AIR; pvx = pdir * 300; }
                break;
            }
            case P_SP: {
                pvx = 0;
                pvy = -20;
                inv = 0.3f;
                prot += dt * 26;
                spTick -= dt;
                if (spTick <= 0) {
                    spTick = 0.11f;
                    atkId++;
                    hitCircle(px, py - 60, 330, 14, 450, -520, false);
                    addSlash(px, py - 60, 150 + rnd.nextFloat() * 60, rnd.nextFloat() * PI * 2, PI * 1.6f, 30, 0.2f, C_BLADE);
                    shake = Math.max(shake, 8);
                }
                if (pt > 1.0f) {
                    pst = P_AIR;
                    prot = 0;
                    atkId++;
                    hitCircle(px, py - 60, 380, 30, 750, -800, true);
                    addParticle(2, px, py - 60, 0, 0, 0.5f, 40, 0xFFFFFFFF, 0);
                    addParticle(2, px, py - 60, 0, 0, 0.35f, 20, C_SCARF, 0);
                    flashT = 0.2f;
                    shake = 22;
                }
                break;
            }
            case P_ATK: {
                float D = ATK_D[atkN], A0 = ATK_A0[atkN], A1 = ATK_A1[atkN];
                pvx *= Math.max(0, 1 - dt * 12);
                if (eA && pt > D * 0.3f) {
                    queued = true;
                    if (inL) pdir = -1;
                    if (inR) pdir = 1;
                }
                if (pt >= A0 && !slashDone) {
                    slashDone = true;
                    float[] lunge = {200, 120, 380};
                    pvx = pdir * lunge[atkN];
                    if (atkN == 0) addSlashDir(px + pdir * 40, py - 78, 108, -1.7f, 2.7f, 26, 0.2f);
                    else if (atkN == 1) addSlashDir(px + pdir * 30, py - 85, 112, 1.2f, -3.0f, 24, 0.2f);
                    else {
                        addSlashDir(px + pdir * 35, py - 95, 145, -2.6f, 3.5f, 38, 0.26f);
                        addParticle(2, px + pdir * 150, GY, 0, 0, 0.35f, 10, 0xFFFFFFFF, 0);
                        for (int i = 0; i < 8; i++)
                            addParticle(1, px + pdir * (110 + rnd.nextFloat() * 90), GY - 5, pdir * rnd.nextFloat() * 200, -rnd.nextFloat() * 260, 0.5f, 10 + rnd.nextFloat() * 10, 0xFF8E6E58, 0);
                    }
                }
                if (pt >= A0 && pt <= A1) {
                    if (atkN == 0) hitBox(px, px + pdir * 155, py - 145, py - 5, 10, pdir * 280, 0, false);
                    else if (atkN == 1) hitBox(px - pdir * 20, px + pdir * 135, py - 210, py, 12, pdir * 120, -720, false);
                    else hitBox(px, px + pdir * 200, py - 175, py + 10, 24, pdir * 720, -380, true);
                }
                if (eD && pt > A1 && dashCd <= 0) { startDash(); break; }
                if (pt >= D) {
                    if (queued && atkN < 2) startAttack(atkN + 1);
                    else pst = P_IDLE;
                }
                break;
            }
            case P_AIRATK: {
                prot = (pt / 0.32f) * PI * 2 * pdir;
                if (pvy > 120) pvy = 120;
                float mv = (inL ? -1 : 0) + (inR ? 1 : 0);
                pvx += (mv * 300 - pvx) * Math.min(1, dt * 6);
                if (pt < 0.02f + dt) addSlash(px, py - 60, 118, rnd.nextFloat() * PI, PI * 1.8f * pdir, 22, 0.22f, C_BLADE);
                if (pt > 0.04f && pt < 0.27f) hitCircle(px, py - 60, 125, 12, 220, -330, false);
                if (pt > 0.32f || ground) { pst = ground ? P_IDLE : P_AIR; prot = 0; }
                break;
            }
            default: {
                float mv = (inL ? -1 : 0) + (inR ? 1 : 0);
                if (mv != 0) pdir = mv > 0 ? 1 : -1;
                pvx += (mv * 410 - pvx) * Math.min(1, dt * (ground ? 18 : 8));
                if (eS && sp >= 100) {
                    pst = P_SP; pt = 0; sp = 0; spTick = 0; flashT = 0.15f;
                    banner = "필살 · 회오리 베기"; bannerT = 0.9f;
                    break;
                }
                if (eD && dashCd <= 0) { startDash(); break; }
                if (eA) {
                    if (ground) startAttack(0);
                    else { pst = P_AIRATK; pt = 0; atkId++; if (pvy > -150) pvy = -150; }
                    break;
                }
                if (eJ && ground) {
                    pvy = -980;
                    for (int i = 0; i < 5; i++)
                        addParticle(1, px, GY - 4, (rnd.nextFloat() - 0.5f) * 240, -rnd.nextFloat() * 80, 0.4f, 8 + rnd.nextFloat() * 6, 0xFF8E6E58, 0);
                    ground = false;
                }
                pst = ground ? (Math.abs(pvx) > 40 ? P_RUN : P_IDLE) : P_AIR;
            }
        }

        if (pst != P_DASH && pst != P_SP) pvy += G * dt;
        px += pvx * dt;
        py += pvy * dt;
        if (py >= GY) {
            if (pvy > 700) {
                for (int i = 0; i < 6; i++)
                    addParticle(1, px, GY - 4, (rnd.nextFloat() - 0.5f) * 300, -rnd.nextFloat() * 90, 0.4f, 8 + rnd.nextFloat() * 8, 0xFF8E6E58, 0);
            }
            py = GY;
            pvy = 0;
        }
        if (px < 40) px = 40;
        if (px > WORLD - 40) px = WORLD - 40;
        if (Math.abs(pvx) > 40) runPh += dt * Math.abs(pvx) * 0.033f;
        computePlayerPose(dt);
    }

    private void startAttack(int n) {
        pst = P_ATK;
        atkN = n;
        pt = 0;
        queued = false;
        slashDone = false;
        atkId++;
    }

    private void startDash() {
        pst = P_DASH;
        pt = 0;
        dashCd = 0.5f;
        atkId++;
        inv = 0.25f;
        float mv = (inL ? -1 : 0) + (inR ? 1 : 0);
        if (mv != 0) pdir = mv > 0 ? 1 : -1;
    }

    private void spawn(float dt) {
        spawnT -= dt;
        int alive = 0;
        for (Enemy e : enemies) if (!e.dead) alive++;
        if (spawned < total - 1) {
            if (spawnT <= 0 && alive < maxOn) {
                spawnEnemy(pickType());
                spawnT = 0.2f + rnd.nextFloat() * (0.6f - stage * 0.06f);
            }
        } else if (!bossSpawned && alive <= 2) {
            spawnEnemy(T_BOSS);
            bossSpawned = true;
            banner = "적장 등장!";
            bannerT = 1.8f;
            shake = 16;
        }
    }

    private int pickType() {
        float r = rnd.nextFloat();
        if (stage == 0) return T_GRUNT;
        if (stage == 1) return r < 0.75f ? T_GRUNT : T_FAST;
        if (stage == 2) return r < 0.55f ? T_GRUNT : r < 0.8f ? T_FAST : T_THROW;
        return r < 0.45f ? T_GRUNT : r < 0.7f ? T_FAST : r < 0.85f ? T_THROW : T_HEAVY;
    }

    private void spawnEnemy(int type) {
        Enemy e = new Enemy();
        e.type = type;
        e.color = E_COLOR[type];
        float side = rnd.nextBoolean() ? -1 : 1;
        e.x = side < 0 ? camX - 60 - rnd.nextFloat() * 140 : camX + vw + 60 + rnd.nextFloat() * 140;
        if (e.x < -150) e.x = -150;
        if (e.x > WORLD + 150) e.x = WORLD + 150;
        e.y = GY;
        e.off = rnd.nextFloat() * 40;
        e.cd = rnd.nextFloat() * 0.6f;
        e.animPh = rnd.nextFloat() * 6;
        float hpMul = 1 + stage * 0.12f;
        switch (type) {
            case T_GRUNT: e.s = 1f; e.hp = 20; e.speed = 160 + rnd.nextFloat() * 60; e.range = 55; e.wind = 0.45f; e.dmg = 6; e.weapon = 0; break;
            case T_FAST: e.s = 0.9f; e.hp = 14; e.speed = 290 + rnd.nextFloat() * 60; e.range = 50; e.wind = 0.3f; e.dmg = 5; e.weapon = 2; break;
            case T_THROW: e.s = 0.95f; e.hp = 16; e.speed = 150; e.range = 0; e.wind = 0.6f; e.dmg = 8; e.weapon = 0; break;
            case T_HEAVY: e.s = 1.35f; e.hp = 80; e.speed = 110; e.range = 85; e.wind = 0.7f; e.dmg = 15; e.weapon = 3; break;
            default: e.s = 2.0f; e.hp = 220 + stage * 90; e.speed = 130; e.range = 130; e.wind = 0.6f; e.dmg = 20; e.weapon = 4; e.boss = true;
        }
        if (!e.boss) e.hp *= hpMul;
        e.maxHp = e.hp;
        enemies.add(e);
        spawned++;
    }

    private void updateEnemies(float dt, boolean ai) {
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if (e.dead) {
                e.vy += G * dt;
                e.x += e.vx * dt;
                e.y += e.vy * dt;
                e.rot += e.spin * dt;
                if (e.y >= GY) {
                    e.y = GY;
                    if (!e.bounced && e.vy > 250) {
                        e.vy = -e.vy * 0.3f;
                        e.vx *= 0.5f;
                        e.bounced = true;
                        addParticle(1, e.x, GY - 4, 0, -40, 0.4f, 12 * e.s, 0xFF8E6E58, 0);
                    } else {
                        e.vy = 0;
                        e.vx *= Math.max(0, 1 - dt * 8);
                        e.spin = 0;
                        float tgt = e.dir > 0 ? -PI / 2 : PI / 2;
                        float cur = e.rot % (PI * 2);
                        e.rot = cur + (tgt - cur) * Math.min(1, dt * 10);
                        e.fade += dt;
                    }
                }
                if (e.fade > 1.3f) enemies.remove(i);
                continue;
            }
            e.flash -= dt;
            e.cd -= dt;
            boolean ground = e.y >= GY - 0.5f;
            float dx = px - e.x, adx = Math.abs(dx);
            int face = dx > 0 ? 1 : -1;
            if (!ai) { e.vx *= 0.9f; }
            else switch (e.state) {
                case E_HURT:
                    e.t -= dt;
                    if (ground) e.vx *= Math.max(0, 1 - dt * 7);
                    if (e.t <= 0 && ground) e.state = E_WALK;
                    break;
                case E_WALK: {
                    e.dir = face;
                    float want;
                    if (e.type == T_THROW) want = adx > 560 ? face * e.speed : adx < 320 ? -face * e.speed * 0.8f : 0;
                    else want = adx > e.range + e.off ? face * e.speed : 0;
                    if (pst == P_DEAD) want = 0;
                    e.vx += (want - e.vx) * Math.min(1, dt * 10);
                    if (Math.abs(e.vx) > 10) e.animPh += dt * Math.abs(e.vx) * 0.04f;
                    if (pst != P_DEAD && e.cd <= 0 && ground) {
                        if (e.type == T_THROW) {
                            if (adx < 700 && adx > 180) { e.state = E_WIND; e.t = e.wind; }
                        } else if (adx <= e.range + e.off + 8 && Math.abs(py - e.y) < 130) {
                            e.state = E_WIND; e.t = e.wind;
                        }
                    }
                    break;
                }
                case E_WIND:
                    e.vx *= Math.max(0, 1 - dt * 10);
                    e.t -= dt;
                    if (e.t <= 0) {
                        e.state = E_ATK;
                        e.t = 0.24f;
                        e.fired = false;
                        if (e.type == T_THROW) throwStone(e);
                        else e.vx = e.dir * (e.boss ? 260 : 180);
                    }
                    break;
                case E_ATK:
                    e.t -= dt;
                    e.vx *= Math.max(0, 1 - dt * 6);
                    if (!e.fired && e.type != T_THROW) {
                        e.fired = true;
                        if (e.weapon >= 2) {
                            float r = e.boss ? 120 : e.weapon == 3 ? 70 : 50;
                            addSlashColor(e.x + e.dir * 20 * e.s, e.y - 60 * e.s, r, e.dir, -1.4f, 2.4f, e.boss ? 30 : 16, 0.2f, e.boss ? 0xFFB02020 : 0xFFDDDDDD);
                        }
                        float reach = e.range + e.off + 40 * e.s;
                        if (adx < reach && (dx * e.dir) > -20 && py > e.y - 130 * e.s)
                            hurtPlayer(e.dmg, e.dir, e.boss || e.type == T_HEAVY);
                    }
                    if (e.t <= 0) { e.state = E_WALK; e.cd = 0.5f + rnd.nextFloat() * 0.9f; }
                    break;
            }
            e.vy += G * dt;
            e.x += e.vx * dt;
            e.y += e.vy * dt;
            if (e.y >= GY) { e.y = GY; e.vy = 0; }
            if (e.x < -250) e.x = -250;
            if (e.x > WORLD + 250) e.x = WORLD + 250;
            computeEnemyPose(e);
        }
    }

    private void throwStone(Enemy e) {
        float sx = e.x + e.dir * 10, sy = e.y - 95 * e.s;
        float dx = px - sx;
        float spd = 620;
        float T = Math.max(0.35f, Math.abs(dx) / spd);
        float gs = 1500;
        float vy = ((py - 60 - sy) - 0.5f * gs * T * T) / T;
        stones.add(new float[]{sx, sy, dx / T, vy, 0});
    }

    private void updateStones(float dt) {
        for (int i = stones.size() - 1; i >= 0; i--) {
            float[] s = stones.get(i);
            s[3] += 1500 * dt;
            s[0] += s[2] * dt;
            s[1] += s[3] * dt;
            s[4] += dt * 12;
            float dx = s[0] - px, dy = s[1] - (py - 55);
            if (dx * dx + dy * dy < 34 * 34 && pst != P_DEAD && inv <= 0 && pst != P_DASH && pst != P_SP) {
                hurtPlayer(8, s[2] > 0 ? 1 : -1, false);
                stones.remove(i);
                continue;
            }
            if (s[1] >= GY) {
                addParticle(1, s[0], GY - 4, 0, -30, 0.3f, 8, 0xFF8E6E58, 0);
                stones.remove(i);
            }
        }
    }

    private void hurtPlayer(float dmg, int dir, boolean heavy) {
        if (inv > 0 || pst == P_DEAD || pst == P_DASH || pst == P_SP) return;
        hp -= dmg;
        inv = 0.7f;
        redT = 0.25f;
        shake = Math.max(shake, heavy ? 16 : 9);
        pvx = dir * (heavy ? 520 : 280);
        pvy = heavy ? -480 : -200;
        prot = 0;
        for (int i = 0; i < 8; i++)
            addParticle(0, px, py - 60, (rnd.nextFloat() - 0.5f) * 800, -rnd.nextFloat() * 500, 0.3f, 4, 0xFFFFFFFF, 0);
        if (hp <= 0) {
            hp = 0;
            pst = P_DEAD;
            pt = 0;
            slowT = 1.5f;
            banner = "패배...";
            bannerT = 1.5f;
        } else {
            pst = P_HURT;
            pt = 0;
        }
    }

    // ===== 타격 판정 =====
    private void hitBox(float x0, float x1, float y0, float y1, float dmg, float kbx, float kby, boolean heavy) {
        float lx = Math.min(x0, x1), rx = Math.max(x0, x1);
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.dead || e.lastHit == atkId) continue;
            float w = 18 * e.s;
            if (e.x + w < lx || e.x - w > rx || e.y < y0 || e.y - 105 * e.s > y1) continue;
            damage(e, dmg, kbx, kby, heavy);
        }
        // 돌멩이 튕겨내기
        for (int i = stones.size() - 1; i >= 0; i--) {
            float[] s = stones.get(i);
            if (s[0] > lx && s[0] < rx && s[1] > y0 && s[1] < y1) {
                burst(s[0], s[1], 6, 0xFFFFFFFF);
                stones.remove(i);
            }
        }
    }

    private void hitCircle(float cx, float cy, float r, float dmg, float kb, float kby, boolean heavy) {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.dead || e.lastHit == atkId) continue;
            float dx = e.x - cx, dy = (e.y - 50 * e.s) - cy, rr = r + 20 * e.s;
            if (dx * dx + dy * dy > rr * rr) continue;
            damage(e, dmg, (dx >= 0 ? 1 : -1) * kb, kby, heavy);
        }
        for (int i = stones.size() - 1; i >= 0; i--) {
            float[] s = stones.get(i);
            float dx = s[0] - cx, dy = s[1] - cy;
            if (dx * dx + dy * dy < r * r) { burst(s[0], s[1], 6, 0xFFFFFFFF); stones.remove(i); }
        }
    }

    private void damage(Enemy e, float dmg, float kbx, float kby, boolean heavy) {
        e.lastHit = atkId;
        e.hp -= dmg;
        e.flash = 0.08f;
        int dir = kbx >= 0 ? 1 : -1;
        float armor = e.boss ? 0.12f : e.type == T_HEAVY ? 0.4f : 1f;
        e.vx = kbx * armor;
        if (kby != 0) e.vy = kby * armor;
        if (!e.boss && e.type != T_HEAVY) { e.state = E_HURT; e.t = 0.32f; }
        else if (heavy && e.state == E_WIND) { e.state = E_HURT; e.t = 0.25f; }

        float hx = e.x - dir * 8, hy = e.y - 58 * e.s;
        burst(hx, hy, heavy ? 14 : 8, 0xFFFFFFFF);
        addParticle(3, hx, hy - 30, dir * 60, -220, 0.55f, heavy ? 34 : 26, 0xFF2B1D16, Math.round(dmg));

        combo++;
        comboT = 1.6f;
        comboPop = 1f;
        if (combo > maxCombo) maxCombo = combo;
        sp = Math.min(100, sp + (e.boss ? 1.5f : 3.5f));
        hitStop = Math.max(hitStop, heavy ? 0.09f : 0.045f);
        shake = Math.max(shake, heavy ? 14 : 6);

        if (e.hp <= 0) {
            e.dead = true;
            e.dir = dir;
            float m = e.boss ? 0.5f : 1f;
            e.vx = dir * (450 + rnd.nextFloat() * 450) * m;
            e.vy = -(450 + rnd.nextFloat() * 520) * m;
            e.spin = dir * (8 + rnd.nextFloat() * 10);
            killed++;
            hp = Math.min(100, hp + 0.6f);
            burst(hx, hy, 12, e.boss ? 0xFFD23A3A : 0xFFFFF2C8);
            addParticle(2, hx, hy, 0, 0, 0.3f, 6, 0xFFFFFFFF, 0);
            if (e.boss) { slowT = 1.0f; flashT = 0.2f; shake = 24; hitStop = 0.15f; }
            if (killed % 50 == 0 && killed < total) { banner = killed + "명 돌파!"; bannerT = 1.2f; }
        }
    }

    // ================= 포즈 =================
    private void computePlayerPose(float dt) {
        float[] tg = tmpPose;
        switch (pst) {
            case P_RUN: runPose(tg, runPh, 0.35f, 1f); break;
            case P_AIR: lerpPose(tg, PO_JUMP, PO_FALL, clamp01((pvy + 400) / 900f)); break;
            case P_ATK: {
                float D = ATK_D[atkN], A0 = ATK_A0[atkN], A1 = ATK_A1[atkN];
                float[] A = PO_ATK_A[atkN], B = PO_ATK_B[atkN];
                if (pt < A0) lerpPose(pose, PO_IDLE, A, easeOut(pt / A0));
                else if (pt < A1) lerpPose(pose, A, B, easeOut((pt - A0) / (A1 - A0)));
                else lerpPose(pose, B, PO_IDLE, clamp01((pt - A1) / (D - A1)) * 0.5f);
                return;
            }
            case P_AIRATK: System.arraycopy(PO_AIRATK, 0, tg, 0, 10); break;
            case P_DASH: System.arraycopy(PO_DASH, 0, tg, 0, 10); break;
            case P_SP: System.arraycopy(PO_SP, 0, tg, 0, 10); break;
            case P_HURT: case P_DEAD: System.arraycopy(PO_HURT, 0, tg, 0, 10); break;
            default: {
                System.arraycopy(PO_IDLE, 0, tg, 0, 10);
                float b = (float) Math.sin(time * 3) * 0.04f;
                tg[0] += b; tg[3] += b; tg[1] -= b;
            }
        }
        float k = Math.min(1, dt * 28);
        for (int i = 0; i < 10; i++) pose[i] += (tg[i] - pose[i]) * k;
    }

    private void computeEnemyPose(Enemy e) {
        float[] p = e.pose;
        switch (e.state) {
            case E_WIND:
                if (e.type == T_THROW) setPose(p, -0.2f, -0.5f, 0.8f, 2.6f, 0.5f, -0.4f, -0.2f, 0.4f, -0.4f, 0f);
                else if (e.weapon == 3 || e.boss) setPose(p, -0.3f, -0.6f, 1.0f, 2.9f, 0.4f, -0.5f, -0.2f, 0.5f, -0.5f, 0.5f);
                else setPose(p, -0.2f, 0.4f, 1.2f, -1.3f, 1.8f, -0.4f, -0.2f, 0.5f, -0.4f, 1.0f);
                break;
            case E_ATK:
                if (e.weapon == 3 || e.boss) setPose(p, 0.55f, -1.0f, 0.6f, 1.2f, 0.1f, -0.8f, -0.1f, 0.9f, -0.9f, 0.1f);
                else setPose(p, 0.35f, -0.9f, 0.7f, 1.6f, 0.05f, -0.7f, -0.1f, 0.8f, -0.6f, 0.0f);
                break;
            case E_HURT:
                setPose(p, -0.5f, 2.3f, 0.5f, 1.9f, 0.6f, -0.5f, -0.3f, 0.3f, -0.5f, 0.6f);
                break;
            default:
                if (Math.abs(e.vx) > 15) runPose(p, e.animPh, 0.22f, 0.8f);
                else {
                    setPose(p, 0.08f, -0.3f, 0.9f, 0.4f, 1.1f, -0.3f, -0.2f, 0.35f, -0.3f, 0.9f);
                    p[0] += (float) Math.sin(time * 3 + e.animPh) * 0.04f;
                }
        }
    }

    private static void runPose(float[] o, float ph, float lean, float amp) {
        float s = (float) Math.sin(ph), c = (float) Math.cos(ph);
        o[0] = lean;
        o[1] = 0.7f * s * amp;
        o[2] = 0.9f;
        o[3] = -0.7f * s * amp + 0.3f;
        o[4] = 1.0f;
        o[5] = -0.8f * s * amp;
        o[6] = -0.25f - 0.7f * Math.max(0, c) * amp;
        o[7] = 0.8f * s * amp;
        o[8] = -0.25f - 0.7f * Math.max(0, -c) * amp;
        o[9] = 0.6f;
    }

    private static void setPose(float[] p, float... v) { System.arraycopy(v, 0, p, 0, 10); }

    private static void lerpPose(float[] out, float[] a, float[] b, float t) {
        for (int i = 0; i < 10; i++) out[i] = a[i] + (b[i] - a[i]) * t;
    }

    private static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static float easeOut(float t) { t = clamp01(t); return 1 - (1 - t) * (1 - t) * (1 - t); }

    // ================= 이펙트 =================
    private void addParticle(int type, float x, float y, float vx, float vy, float life, float size, int color, float val) {
        int i = ptNext;
        ptNext = (ptNext + 1) % PMAX;
        ptType[i] = type; ptX[i] = x; ptY[i] = y; ptVX[i] = vx; ptVY[i] = vy;
        ptLife[i] = life; ptMax[i] = life; ptSize[i] = size; ptColor[i] = color; ptVal[i] = val;
    }

    private void burst(float x, float y, int n, int color) {
        for (int i = 0; i < n; i++) {
            float a = rnd.nextFloat() * PI * 2, v = 300 + rnd.nextFloat() * 700;
            addParticle(0, x, y, (float) Math.cos(a) * v, (float) Math.sin(a) * v, 0.15f + rnd.nextFloat() * 0.15f, 3 + rnd.nextFloat() * 3, color, 0);
        }
    }

    /** dir 기준 각도(앞쪽 기준)로 슬래시 생성 — 플레이어 방향에 따라 좌우 반전 */
    private void addSlashDir(float x, float y, float r, float a0, float sweep, float th, float life) {
        addSlashColor(x, y, r, pdir, a0, sweep, th, life, C_BLADE);
    }

    private void addSlashColor(float x, float y, float r, int dir, float a0, float sweep, float th, float life, int col) {
        if (dir < 0) { a0 = PI - a0; sweep = -sweep; }
        addSlash(x, y, r, a0, sweep, th, life, col);
    }

    private void addSlash(float x, float y, float r, float a0, float sweep, float th, float life, int col) {
        int i = slNext;
        slNext = (slNext + 1) % SMAX;
        slX[i] = x; slY[i] = y; slR[i] = r; slA0[i] = a0; slSw[i] = sweep; slTh[i] = th;
        slLife[i] = life; slMax[i] = life; slCol[i] = col;
    }

    private void updateFx(float dt) {
        for (int i = 0; i < PMAX; i++) {
            if (ptLife[i] <= 0) continue;
            ptLife[i] -= dt;
            ptX[i] += ptVX[i] * dt;
            ptY[i] += ptVY[i] * dt;
            switch (ptType[i]) {
                case 0: ptVX[i] *= Math.max(0, 1 - dt * 6); ptVY[i] *= Math.max(0, 1 - dt * 6); break;
                case 1: ptVX[i] *= Math.max(0, 1 - dt * 4); ptVY[i] *= Math.max(0, 1 - dt * 4); break;
                case 3: ptVY[i] += 900 * dt; break;
            }
        }
        for (int i = 0; i < SMAX; i++) if (slLife[i] > 0) slLife[i] -= dt;
    }

    // ================= 렌더 =================
    private void buildBackground() {
        farPath = mountains(0.2f, 470, 90, 210, 260, 11);
        midPath = mountains(0.45f, 545, 40, 130, 180, 23);
        nearPath = mountains(0.75f, 585, 10, 45, 110, 37);
    }

    private Path mountains(float factor, float base, float hMin, float hMax, float step, long seed) {
        Random r = new Random(seed);
        Path p = new Path();
        float w = WORLD * factor + vw + 400;
        p.moveTo(-200, VH);
        p.lineTo(-200, base);
        for (float x = -200; x <= w; x += step * (0.6f + r.nextFloat() * 0.8f)) {
            p.lineTo(x, base - hMin - r.nextFloat() * (hMax - hMin));
            p.lineTo(x + step * 0.5f, base - r.nextFloat() * hMin * 0.5f);
        }
        p.lineTo(w, VH);
        p.close();
        return p;
    }

    private void render(Canvas c) {
        c.save();
        c.scale(sc, sc);
        float cam = state == ST_TITLE ? WORLD / 2 - vw / 2 : camX;

        // 배경 (패럴랙스)
        c.drawColor(C_SKY);
        fill.setColor(C_SUN);
        c.drawCircle(vw * 0.72f - cam * 0.03f, 250, 115, fill);
        drawLayer(c, farPath, C_FAR, cam * 0.2f);
        drawLayer(c, midPath, C_MID, cam * 0.45f);
        drawLayer(c, nearPath, C_NEAR, cam * 0.75f);

        float shx = (rnd.nextFloat() - 0.5f) * shake, shy = (rnd.nextFloat() - 0.5f) * shake;
        c.save();
        c.translate(-cam + shx, shy);

        // 지면 + 소품
        fill.setColor(C_GROUND);
        c.drawRect(cam - 50, GY, cam + vw + 50, VH + 20, fill);
        fill.setColor(C_GTOP);
        c.drawRect(cam - 50, GY, cam + vw + 50, GY + 8, fill);
        drawGate(c, 520);
        drawGate(c, 1650);
        drawGate(c, 2550);
        fill.setColor(C_GTOP);
        c.drawRect(-30, GY - 260, -10, GY, fill);
        c.drawRect(WORLD + 10, GY - 260, WORLD + 30, GY, fill);

        // 적 (죽은 것 먼저)
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (!e.dead) continue;
            float a = clamp01(1 - (e.fade - 0.8f) / 0.5f);
            drawStick(c, e.x, e.y, e.s, e.dir * -1, PO_LIMP, e.color, e.rot, e.weapon, false, a, true);
        }
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.dead) continue;
            int col = e.flash > 0 ? 0xFFFFFFFF : e.state == E_WIND && ((int) (time * 20) & 1) == 0 ? lighten(e.color) : e.color;
            drawStick(c, e.x, e.y, e.s, e.dir, e.pose, col, 0, e.weapon, false, 1, false);
            if (e.boss) { // 적장 투구 뿔
                fill.setColor(col);
                path.reset();
                float hx = e.x + e.dir * 18 * e.s, hy = e.y - 112 * e.s;
                path.moveTo(hx - 14 * e.s, hy);
                path.lineTo(hx - 26 * e.s, hy - 34 * e.s);
                path.lineTo(hx, hy - 8 * e.s);
                path.lineTo(hx + 26 * e.s, hy - 34 * e.s);
                path.lineTo(hx + 14 * e.s, hy);
                path.close();
                c.drawPath(path, fill);
            }
        }

        // 플레이어
        if (state != ST_TITLE) {
            boolean blink = inv > 0 && pst != P_DASH && pst != P_SP && pst != P_DEAD && ((int) (time * 25) & 1) == 0;
            float r = pst == P_DEAD ? -pdir * PI / 2 * clamp01(pt * 3) : prot;
            if (!blink) drawStick(c, px, py, 1f, pdir, pose, C_PLAYER, r, 1, true, 1, pst == P_DEAD);
        } else {
            setPose(tmpPose, 0.12f, -0.35f, 0.9f, 0.5f + (float) Math.sin(time * 3) * 0.04f, 1.0f, -0.3f, -0.25f, 0.4f, -0.35f, 0.9f);
            drawStick(c, WORLD / 2 - vw * 0.22f, GY, 1.3f, 1, tmpPose, C_PLAYER, 0, 1, true, 1, false);
        }

        // 돌
        fill.setColor(0xFF4A3A30);
        for (int i = 0; i < stones.size(); i++) {
            float[] s = stones.get(i);
            c.drawCircle(s[0], s[1], 9, fill);
        }

        drawSlashes(c);
        drawParticles(c);
        c.restore();

        // 화면 효과
        if (flashT > 0) { fill.setColor(Color.argb((int) (Math.min(1, flashT * 4) * 160), 255, 255, 255)); c.drawRect(0, 0, vw, VH, fill); }
        if (redT > 0) { fill.setColor(Color.argb((int) (Math.min(1, redT * 4) * 90), 200, 20, 20)); c.drawRect(0, 0, vw, VH, fill); }

        if (state == ST_TITLE) drawTitle(c);
        else {
            drawHud(c);
            if (state == ST_PLAY) drawControls(c);
            else drawResult(c);
        }
        c.restore();
    }

    private void drawLayer(Canvas c, Path p, int color, float off) {
        c.save();
        c.translate(-off, 0);
        fill.setColor(color);
        c.drawPath(p, fill);
        c.restore();
    }

    private void drawGate(Canvas c, float x) {
        fill.setColor(0xFF6E3A2A);
        c.drawRect(x - 90, GY - 230, x - 72, GY, fill);
        c.drawRect(x + 72, GY - 230, x + 90, GY, fill);
        c.drawRect(x - 125, GY - 250, x + 125, GY - 230, fill);
        c.drawRect(x - 105, GY - 200, x + 105, GY - 188, fill);
    }

    private static int lighten(int c) {
        int r = Math.min(255, Color.red(c) + 90), g = Math.min(255, Color.green(c) + 90), b = Math.min(255, Color.blue(c) + 90);
        return Color.rgb(r, g, b);
    }

    /** 스틱맨 — 각도는 '아래 방향 0, 앞쪽 +' 기준. 단색, 외곽선 없음 */
    private void drawStick(Canvas c, float x, float y, float s, int dir, float[] p, int col, float rot, int weapon,
                           boolean scarf, float alpha, boolean lying) {
        final float T = 24, S = 24, TOR = 36, UA = 19, FA = 19, HR = 11;
        float bkx = sin(p[5]) * T, bky = cos(p[5]) * T;
        float bfx = bkx + sin(p[5] + p[6]) * S, bfy = bky + cos(p[5] + p[6]) * S;
        float fkx = sin(p[7]) * T, fky = cos(p[7]) * T;
        float ffx = fkx + sin(p[7] + p[8]) * S, ffy = fky + cos(p[7] + p[8]) * S;
        float maxDy = Math.max(Math.max(bfy, ffy), Math.max(bky, fky));
        float hx = x, hy = lying ? y - 12 * s : y - maxDy * s;

        int a = Math.round(alpha * 255);
        line.setColor(col);
        line.setAlpha(a);
        line.setStrokeWidth(6.5f * s);
        fill.setColor(col);
        fill.setAlpha(a);

        c.save();
        if (rot != 0) c.rotate(rot * 57.29578f, hx, hy - 20 * s);

        float nx = hx + dir * sin(p[0]) * TOR * s, ny = hy - cos(p[0]) * TOR * s;
        float shx = hx + dir * sin(p[0]) * (TOR - 4) * s, shy = hy - cos(p[0]) * (TOR - 4) * s;
        float headX = hx + dir * sin(p[0]) * (TOR + HR + 2) * s, headY = hy - cos(p[0]) * (TOR + HR + 2) * s;

        // 뒷팔
        limb(c, shx, shy, p[1], p[2], UA, FA, s, dir);
        // 뒷다리
        c.drawLine(hx, hy, hx + dir * bkx * s, hy + bky * s, line);
        c.drawLine(hx + dir * bkx * s, hy + bky * s, hx + dir * bfx * s, hy + bfy * s, line);
        // 목도리
        if (scarf) {
            line.setColor(C_SCARF);
            line.setStrokeWidth(5.5f * s);
            path.reset();
            path.moveTo(nx, ny + 3 * s);
            float sp = Math.max(-1, Math.min(1, pvx / 400f));
            for (int i = 1; i <= 4; i++) {
                float px2 = nx - dir * i * (11 + Math.abs(sp) * 5) * s;
                float py2 = ny + 3 * s + i * (5 - Math.abs(sp) * 3) * s + (float) Math.sin(time * 16 + i * 1.3f) * i * 1.6f * s;
                path.lineTo(px2, py2);
            }
            c.drawPath(path, line);
            line.setColor(col);
            line.setAlpha(a);
            line.setStrokeWidth(6.5f * s);
        }
        // 몸통
        c.drawLine(hx, hy, nx, ny, line);
        // 앞다리
        c.drawLine(hx, hy, hx + dir * fkx * s, hy + fky * s, line);
        c.drawLine(hx + dir * fkx * s, hy + fky * s, hx + dir * ffx * s, hy + ffy * s, line);
        // 머리
        c.drawCircle(headX, headY, HR * s, fill);
        // 앞팔 + 무기
        float ex = shx + dir * sin(p[3]) * UA * s, ey = shy + cos(p[3]) * UA * s;
        float ha = p[3] + p[4];
        float handX = ex + dir * sin(ha) * FA * s, handY = ey + cos(ha) * FA * s;
        c.drawLine(shx, shy, ex, ey, line);
        c.drawLine(ex, ey, handX, handY, line);
        if (weapon > 0) {
            float wa = ha + p[9];
            float wx = dir * sin(wa), wy = cos(wa);
            float len, wid; int wc;
            switch (weapon) {
                case 1: len = 50; wid = 4; wc = C_BLADE; break;
                case 2: len = 20; wid = 4; wc = 0xFFCCCCCC; break;
                case 3: len = 42; wid = 11; wc = col; break;
                default: len = 58; wid = 6; wc = 0xFF8A1C1C; break;
            }
            line.setStrokeWidth(5 * s);
            c.drawLine(handX - wx * 6 * s, handY - wy * 6 * s, handX + wx * 4 * s, handY + wy * 4 * s, line); // 손잡이
            line.setColor(wc);
            line.setAlpha(a);
            line.setStrokeWidth(wid * s);
            c.drawLine(handX + wx * 4 * s, handY + wy * 4 * s, handX + wx * len * s, handY + wy * len * s, line);
        }
        c.restore();
    }

    private void limb(Canvas c, float x, float y, float a, float b, float l1, float l2, float s, int dir) {
        float ex = x + dir * sin(a) * l1 * s, ey = y + cos(a) * l1 * s;
        float hx = ex + dir * sin(a + b) * l2 * s, hy = ey + cos(a + b) * l2 * s;
        c.drawLine(x, y, ex, ey, line);
        c.drawLine(ex, ey, hx, hy, line);
    }

    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }

    private void drawSlashes(Canvas c) {
        final int N = 18;
        for (int i = 0; i < SMAX; i++) {
            if (slLife[i] <= 0) continue;
            float age = slMax[i] - slLife[i];
            float k = Math.min(1f, age / (slMax[i] * 0.35f));
            float alpha = clamp01(slLife[i] / slMax[i] * 1.3f);
            float sw = slSw[i] * k;
            for (int layer = 0; layer < 2; layer++) {
                float th = slTh[i] * (layer == 0 ? 1f : 0.45f);
                path.reset();
                for (int j = 0; j <= N; j++) {
                    float aa = slA0[i] + sw * j / N;
                    float px2 = slX[i] + cos(aa) * slR[i], py2 = slY[i] + sin(aa) * slR[i];
                    if (j == 0) path.moveTo(px2, py2); else path.lineTo(px2, py2);
                }
                for (int j = N; j >= 0; j--) {
                    float aa = slA0[i] + sw * j / N;
                    float t = (float) j / N;
                    float rr = slR[i] - th * (float) Math.sin(PI * Math.pow(t, 0.7));
                    path.lineTo(slX[i] + cos(aa) * rr, slY[i] + sin(aa) * rr);
                }
                path.close();
                int col = layer == 0 ? slCol[i] : 0xFFFFF6D0;
                fill.setColor(col);
                fill.setAlpha((int) (alpha * (layer == 0 ? 210 : 255)));
                c.drawPath(path, fill);
            }
        }
        fill.setAlpha(255);
    }

    private void drawParticles(Canvas c) {
        for (int i = 0; i < PMAX; i++) {
            if (ptLife[i] <= 0) continue;
            float f = ptLife[i] / ptMax[i];
            int a = (int) (clamp01(f * 1.5f) * 255);
            switch (ptType[i]) {
                case 0:
                    line.setColor(ptColor[i]);
                    line.setAlpha(a);
                    line.setStrokeWidth(ptSize[i]);
                    c.drawLine(ptX[i], ptY[i], ptX[i] - ptVX[i] * 0.03f, ptY[i] - ptVY[i] * 0.03f, line);
                    break;
                case 1:
                    fill.setColor(ptColor[i]);
                    fill.setAlpha((int) (f * 200));
                    c.drawCircle(ptX[i], ptY[i], ptSize[i] * (1.6f - f * 0.6f), fill);
                    break;
                case 2:
                    line.setColor(ptColor[i]);
                    line.setAlpha(a);
                    line.setStrokeWidth(ptSize[i] * f + 1);
                    c.drawCircle(ptX[i], ptY[i], 20 + (1 - f) * 260, line);
                    break;
                case 3:
                    text.setColor(ptColor[i]);
                    text.setAlpha(a);
                    text.setTextSize(ptSize[i]);
                    c.drawText(String.valueOf((int) ptVal[i]), ptX[i], ptY[i], text);
                    break;
            }
        }
        text.setAlpha(255);
        fill.setAlpha(255);
    }

    private void drawHud(Canvas c) {
        // HP
        fill.setColor(0x55000000);
        c.drawRect(30, 28, 330, 48, fill);
        fill.setColor(C_SCARF);
        c.drawRect(30, 28, 30 + 300 * hp / 100f, 48, fill);
        // 필살 게이지
        fill.setColor(0x55000000);
        c.drawRect(30, 56, 250, 66, fill);
        fill.setColor(sp >= 100 && ((int) (time * 6) & 1) == 0 ? 0xFFFFFFFF : 0xFFF2B33E);
        c.drawRect(30, 56, 30 + 220 * sp / 100f, 66, fill);

        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(C_TEXT);
        text.setTextSize(22);
        c.drawText("STAGE " + (stage + 1) + "  " + STAGE_NAME[stage], 30, 98, text);

        // 남은 적
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(22);
        c.drawText("남은 적", vw / 2, 40, text);
        text.setTextSize(68);
        c.drawText(String.valueOf(Math.max(0, total - killed)), vw / 2, 104, text);

        // 콤보
        if (combo >= 2) {
            text.setTextAlign(Paint.Align.RIGHT);
            text.setTextSize(52 + comboPop * 18);
            text.setColor(combo >= 50 ? C_SCARF : C_TEXT);
            c.drawText(String.valueOf(combo), vw - 120, 90, text);
            text.setTextSize(22);
            text.setColor(C_TEXT);
            c.drawText("HIT", vw - 70, 90, text);
            text.setTextAlign(Paint.Align.CENTER);
        }

        // 적장 HP
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (!e.boss || e.dead) continue;
            float w = Math.min(520, vw * 0.5f), x0 = vw / 2 - w / 2;
            fill.setColor(0x55000000);
            c.drawRect(x0, 128, x0 + w, 142, fill);
            fill.setColor(0xFF8A1C1C);
            c.drawRect(x0, 128, x0 + w * Math.max(0, e.hp) / e.maxHp, 142, fill);
            text.setTextSize(18);
            text.setColor(C_TEXT);
            c.drawText("적장", vw / 2, 164, text);
        }

        // 배너
        if (bannerT > 0) {
            float a = clamp01(bannerT * 3);
            fill.setColor(Color.argb((int) (a * 150), 0, 0, 0));
            c.drawRect(0, 250, vw, 330, fill);
            text.setColor(Color.argb((int) (a * 255), 255, 255, 255));
            text.setTextSize(44);
            c.drawText(banner, vw / 2, 306, text);
            text.setColor(C_TEXT);
        }
    }

    private void drawControls(Canvas c) {
        drawBtn(c, bL, "◀", inL, 34);
        drawBtn(c, bR, "▶", inR, 34);
        drawBtn(c, bAtk, "베기", inAtk, 30);
        drawBtn(c, bJump, "점프", inJump, 22);
        drawBtn(c, bDash, "대시", inDash, 20);
        // 필살 버튼 (게이지 표시)
        fill.setColor(inSp ? 0x66000000 : 0x33000000);
        c.drawCircle(bSp[0], bSp[1], bSp[2], fill);
        line.setColor(sp >= 100 ? 0xFFF2B33E : 0x55FFFFFF);
        line.setStrokeWidth(6);
        c.drawArc(bSp[0] - bSp[2], bSp[1] - bSp[2], bSp[0] + bSp[2], bSp[1] + bSp[2], -90, 360 * sp / 100f, false, line);
        text.setColor(sp >= 100 ? 0xFFFFFFFF : 0x99FFFFFF);
        text.setTextSize(20);
        c.drawText("필살", bSp[0], bSp[1] + 7, text);
        text.setColor(C_TEXT);
    }

    private void drawBtn(Canvas c, float[] b, String label, boolean on, float ts) {
        fill.setColor(on ? 0x66000000 : 0x33000000);
        c.drawCircle(b[0], b[1], b[2], fill);
        text.setColor(on ? 0xFFFFFFFF : 0xCCFFFFFF);
        text.setTextSize(ts);
        c.drawText(label, b[0], b[1] + ts * 0.35f, text);
    }

    private void drawTitle(Canvas c) {
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(C_TEXT);
        text.setTextSize(110);
        c.drawText("혼자서 300", vw / 2 + 80, 230, text);
        text.setTextSize(28);
        c.drawText("몰려오는 적을 한 놈도 남김없이 베어라", vw / 2 + 80, 285, text);
        if (((int) (time * 2) & 1) == 0) {
            text.setTextSize(30);
            c.drawText("화면을 터치해서 시작", vw / 2 + 80, 420, text);
        }
        if (best > 0) {
            text.setTextSize(20);
            c.drawText("최고 기록 : STAGE " + best + " 클리어", vw / 2 + 80, 465, text);
        }
    }

    private void drawResult(Canvas c) {
        fill.setColor(0x99000000);
        c.drawRect(0, 0, vw, VH, fill);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFFFFFFF);
        String t1, t2, t3;
        if (state == ST_CLEAR) {
            t1 = "STAGE CLEAR";
            t2 = "처치 " + killed + "명  ·  최대 " + maxCombo + " HIT";
            t3 = "터치해서 다음 스테이지 (체력 +40)";
        } else if (state == ST_OVER) {
            t1 = "패배...";
            t2 = "STAGE " + (stage + 1) + "  ·  " + killed + " / " + total + "명 처치";
            t3 = "터치해서 처음부터 재도전";
        } else {
            t1 = "천하무적!";
            t2 = "모든 적을 베었다  ·  최대 " + maxCombo + " HIT";
            t3 = "터치해서 타이틀로";
        }
        text.setTextSize(84);
        c.drawText(t1, vw / 2, 290, text);
        text.setTextSize(30);
        c.drawText(t2, vw / 2, 360, text);
        if (stateT > 0.7f && ((int) (time * 2) & 1) == 0) {
            text.setTextSize(26);
            c.drawText(t3, vw / 2, 450, text);
        }
        text.setColor(C_TEXT);
    }
}
