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
 * 블러드 아레나 — 둥근 머리 + 떠 있는 손발 캐릭터의 사이드뷰 아레나 슈터.
 * 순수 자바(SurfaceView + Canvas), 엔진/라이브러리 없음. 가상 높이 720 기준.
 */
public class GameView extends SurfaceView implements Runnable, SurfaceHolder.Callback {

    static final float VH = 720f, GY = 600f, G = 2400f, PI = (float) Math.PI;
    static final int ST_TITLE = 0, ST_PLAY = 1, ST_OVER = 2;

    // ===== 무기 =====  0 주먹, 1 권총, 2 기관단총, 3 샷건, 4 소총, 5 야구방망이
    static final String[] W_NAME = {"맨손", "권총", "기관단총", "샷건", "소총", "방망이"};
    static final float[] W_DMG = {16, 24, 12, 14, 45, 40};
    static final float[] W_DELAY = {0.32f, 0.22f, 0.075f, 0.7f, 0.42f, 0.45f};
    static final float[] W_SPREAD = {0, 0.025f, 0.08f, 0.2f, 0.006f, 0};
    static final int[] W_PELLET = {0, 1, 1, 6, 1, 0};
    static final int[] W_AMMO = {0, 12, 32, 6, 8, 0};
    static final float[] W_LEN = {0, 22, 34, 44, 60, 0};
    static final float[] W_KICK = {0, 5, 3, 12, 9, 0};

    // 적 타입: 0 권총, 1 방망이, 2 기관단총, 3 샷건, 4 소총
    static final int[] T_WEAPON = {1, 5, 2, 3, 4};
    static final float[] T_HP = {40, 55, 45, 70, 50};
    static final int[] T_COLOR = {0xFF8E8E8E, 0xFF8A7B70, 0xFF7E8690, 0xFF6C6C6C, 0xFF555A60};

    static final int C_WALL = 0xFF474747, C_PANEL = 0xFF3D3D3D, C_FLOOR = 0xFF262626, C_PLAT = 0xFF2E2E2E,
            C_OUT = 0xFF000000, C_BLOOD = 0xFF9A0000, C_DECAL = 0xFF5E0000, C_PLAYER = 0xFFDCDCDC, C_BAND = 0xFFD01818;

    // ===== 시스템 =====
    private Thread thread;
    private volatile boolean running, surfaceReady;
    private final SurfaceHolder holder;
    private final Object lock = new Object();
    private final Random rnd = new Random();
    private final SharedPreferences prefs;
    private float sc = 1f, vw = 1280f, time, stateT;
    private boolean sized;

    // ===== 상태 =====
    private int state = ST_TITLE, wave, waveLeft, kills, best;
    private float spawnT, restT, slowT, hitStop, shake, redT, bannerT, streakT;
    private int streak;
    private String banner = "";

    // ===== 캐릭터 =====
    static class Guy {
        float x, y, vx, vy, aim, hp, maxHp, fireT, walkPh, rot, spin, deadT, hurtT, flash, dropT, kick, punchT,
                think, reaction, aimErr, jumpCd, holdT, wantX;
        int face = 1, weapon, ammo, type, color;
        boolean ground, dead, headless, player;
    }

    private Guy me;
    private final ArrayList<Guy> guys = new ArrayList<>();
    private final ArrayList<float[]> items = new ArrayList<>();   // x, y, vy, weapon, ammo, rot
    private final ArrayList<float[]> shots = new ArrayList<>();   // x, y, vx, vy, dmg, life
    private float[][] plats; // x0, x1, y

    // ===== 파티클 =====
    // 0 탄도선, 1 핏방울, 2 탄피, 3 연기, 4 머리 파편, 5 글자, 6 총구 화염, 7 불꽃
    static final int PMAX = 900;
    private final float[] pX = new float[PMAX], pY = new float[PMAX], pVX = new float[PMAX], pVY = new float[PMAX],
            pLife = new float[PMAX], pMax = new float[PMAX], pSize = new float[PMAX], pRot = new float[PMAX];
    private final int[] pType = new int[PMAX], pCol = new int[PMAX];
    private final String[] pText = new String[PMAX];
    private int pNext;

    static final int DMAX = 500;
    private final float[] dX = new float[DMAX], dY = new float[DMAX], dRx = new float[DMAX], dRy = new float[DMAX];
    private int dNext, dCount;

    // ===== 입력 (플로팅 듀얼 스틱) =====
    private int moveId = -1, aimId = -1;
    private float mOx, mOy, mX, mY, aOx, aOy, aX, aY;
    private float inMoveX, inMoveY, inAimAng;
    private boolean inAim, jumpHeld, dropHeld, edJump, edDrop, edPick, tap;
    private final float[] bPick = new float[3];
    static final float STICK_R = 75;

    // ===== 그리기 =====
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        prefs = ctx.getSharedPreferences("arena", Context.MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
    }

    // ================= 라이프사이클 =================
    public void resume() { running = true; thread = new Thread(this, "game"); thread.start(); }

    public void pause() {
        running = false;
        if (thread != null) try { thread.join(); } catch (InterruptedException ignored) { }
        synchronized (lock) { releaseAll(); }
    }

    @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; }

    @Override
    public void surfaceChanged(SurfaceHolder h, int f, int w, int hgt) {
        synchronized (lock) {
            sc = hgt / VH;
            vw = w / sc;
            plats = new float[][]{
                    {vw * 0.10f, vw * 0.36f, 440},
                    {vw * 0.64f, vw * 0.90f, 440},
                    {vw * 0.38f, vw * 0.62f, 290}};
            bPick[0] = vw - 95; bPick[1] = 250; bPick[2] = 52;
            sized = true;
        }
        surfaceReady = true;
    }

    @Override
    public void run() {
        long last = System.nanoTime();
        while (running) {
            if (!surfaceReady || !sized) {
                try { Thread.sleep(16); } catch (InterruptedException ignored) { }
                last = System.nanoTime();
                continue;
            }
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - last) / 1e9f);
            last = now;
            Canvas c = null;
            try {
                c = Build.VERSION.SDK_INT >= 26 ? holder.lockHardwareCanvas() : holder.lockCanvas();
                if (c == null) continue;
                synchronized (lock) { update(dt); render(c); }
            } catch (Exception ignored) {
            } finally {
                if (c != null) try { holder.unlockCanvasAndPost(c); } catch (Exception ignored) { }
            }
        }
    }

    // ================= 입력 =================
    private void releaseAll() { moveId = aimId = -1; inMoveX = inMoveY = 0; inAim = false; jumpHeld = dropHeld = false; }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        synchronized (lock) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_CANCEL) { releaseAll(); return true; }
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
                tap = true;
                int idx = e.getActionIndex();
                int id = e.getPointerId(idx);
                float x = e.getX(idx) / sc, y = e.getY(idx) / sc;
                float dx = x - bPick[0], dy = y - bPick[1];
                if (state == ST_PLAY && nearItem() >= 0 && dx * dx + dy * dy < bPick[2] * bPick[2] * 1.6f) edPick = true;
                else if (x < vw * 0.5f && moveId < 0) { moveId = id; mOx = mX = x; mOy = mY = y; }
                else if (x >= vw * 0.5f && aimId < 0) { aimId = id; aOx = aX = x; aOy = aY = y; }
            }
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) {
                int id = e.getPointerId(e.getActionIndex());
                if (id == moveId) { moveId = -1; inMoveX = inMoveY = 0; jumpHeld = dropHeld = false; }
                if (id == aimId) { aimId = -1; inAim = false; }
            }
            for (int i = 0; i < e.getPointerCount(); i++) {
                int id = e.getPointerId(i);
                float x = e.getX(i) / sc, y = e.getY(i) / sc;
                if (id == moveId) { mX = x; mY = y; }
                if (id == aimId) { aX = x; aY = y; }
            }
            if (moveId >= 0) {
                float dx = mX - mOx, dy = mY - mOy, len = (float) Math.hypot(dx, dy);
                if (len > STICK_R) { mOx = mX - dx / len * STICK_R; mOy = mY - dy / len * STICK_R; } // 기준점이 손가락 따라옴
                inMoveX = clamp((mX - mOx) / STICK_R, -1, 1);
                inMoveY = clamp((mY - mOy) / STICK_R, -1, 1);
                if (Math.abs(inMoveX) < 0.15f) inMoveX = 0;
                boolean j = inMoveY < -0.55f, d = inMoveY > 0.65f;
                if (j && !jumpHeld) edJump = true;
                if (d && !dropHeld) edDrop = true;
                jumpHeld = j; dropHeld = d;
            }
            if (aimId >= 0) {
                float dx = aX - aOx, dy = aY - aOy, len = (float) Math.hypot(dx, dy);
                if (len > STICK_R) { aOx = aX - dx / len * STICK_R; aOy = aY - dy / len * STICK_R; }
                if (len > 14) { inAim = true; inAimAng = (float) Math.atan2(dy, dx); }
            }
        }
        return true;
    }

    // ================= 게임 흐름 =================
    private void startGame() {
        guys.clear(); items.clear(); shots.clear();
        dCount = 0; dNext = 0;
        for (int i = 0; i < PMAX; i++) pLife[i] = 0;
        me = new Guy();
        me.player = true;
        me.x = vw / 2; me.y = GY;
        me.hp = me.maxHp = 100;
        me.weapon = 1; me.ammo = -1; // 기본 권총은 무한탄
        me.color = C_PLAYER;
        guys.add(me);
        wave = 0; kills = 0;
        nextWave();
        state = ST_PLAY; stateT = 0;
        edJump = edDrop = edPick = false;
    }

    private void nextWave() {
        wave++;
        waveLeft = 4 + wave * 2;
        spawnT = 1.5f;
        banner = "WAVE " + wave;
        bannerT = 1.8f;
    }

    private void update(float rdt) {
        time += rdt;
        stateT += rdt;
        boolean tapped = tap;
        tap = false;
        if (state == ST_TITLE) { if (tapped && stateT > 0.4f) startGame(); return; }

        float dt = rdt;
        if (hitStop > 0) { hitStop -= rdt; dt *= 0.08f; }
        if (slowT > 0) { slowT -= rdt; dt *= 0.35f; }
        if (state == ST_OVER) dt *= 0.4f;

        if (state == ST_PLAY) updatePlayer(dt);
        for (int i = guys.size() - 1; i >= 0; i--) {
            Guy g = guys.get(i);
            if (!g.player && !g.dead && state == ST_PLAY) think(g, dt);
            physics(g, dt);
            if (g.dead && !g.player) {
                g.deadT += dt;
                if (g.deadT > 25 && guys.size() > 14) guys.remove(i);
            }
        }
        updateShots(dt);
        updateItems(dt);
        updateFx(dt);
        if (state == ST_PLAY) spawn(dt);

        shake *= (float) Math.exp(-rdt * 10);
        redT -= rdt;
        bannerT -= rdt;
        streakT -= dt;
        if (streakT <= 0) streak = 0;

        if (state == ST_PLAY && me.dead) {
            state = ST_OVER; stateT = 0; slowT = 1.2f;
            if (wave > best) { best = wave; prefs.edit().putInt("best", best).apply(); }
        }
        if (state == ST_OVER && tapped && stateT > 1.5f) startGame();
    }

    private int aliveEnemies() {
        int n = 0;
        for (Guy g : guys) if (!g.player && !g.dead) n++;
        return n;
    }

    private void spawn(float dt) {
        int alive = aliveEnemies();
        if (waveLeft <= 0) {
            if (alive == 0) {
                if (restT <= 0) { restT = 2.2f; banner = "WAVE " + wave + " 클리어"; bannerT = 1.5f; me.hp = Math.min(me.maxHp, me.hp + 30); }
                restT -= dt;
                if (restT <= 0) nextWave();
            }
            return;
        }
        spawnT -= dt;
        if (spawnT > 0 || alive >= Math.min(2 + wave, 9)) return;
        spawnT = 0.6f + rnd.nextFloat() * Math.max(0.3f, 1.6f - wave * 0.12f);
        waveLeft--;

        int type;
        float r = rnd.nextFloat();
        if (wave == 1) type = r < 0.6f ? 0 : 1;
        else if (wave == 2) type = r < 0.45f ? 0 : r < 0.75f ? 1 : 2;
        else if (wave == 3) type = r < 0.3f ? 0 : r < 0.5f ? 1 : r < 0.8f ? 2 : 3;
        else type = r < 0.2f ? 0 : r < 0.4f ? 1 : r < 0.6f ? 2 : r < 0.8f ? 3 : 4;

        Guy e = new Guy();
        e.type = type;
        e.weapon = T_WEAPON[type];
        e.ammo = 9999;
        e.hp = e.maxHp = T_HP[type] * (1 + wave * 0.05f);
        e.color = T_COLOR[type];
        e.reaction = 0.6f + rnd.nextFloat() * 0.5f;
        int door = rnd.nextInt(3);
        if (door == 0) { e.x = -30; e.y = GY; }
        else if (door == 1) { e.x = vw + 30; e.y = GY; }
        else { e.x = vw * (0.42f + rnd.nextFloat() * 0.16f); e.y = -60; } // 천장 해치에서 떨어짐
        e.face = e.x < me.x ? 1 : -1;
        e.aim = e.face > 0 ? 0 : PI;
        e.wantX = e.x;
        guys.add(e);
    }

    // ================= 플레이어 =================
    private void updatePlayer(float dt) {
        Guy p = me;
        boolean eJ = edJump, eD = edDrop, eP = edPick;
        edJump = edDrop = edPick = false;
        if (p.dead) return;
        p.fireT -= dt;
        p.punchT -= dt;
        p.kick *= (float) Math.exp(-dt * 18);

        float target = inMoveX * 340;
        p.vx += (target - p.vx) * Math.min(1, dt * (p.ground ? 14 : 6));
        if (inMoveX != 0) p.face = inMoveX > 0 ? 1 : -1;
        if (eJ && p.ground) { p.vy = -930; p.ground = false; puff(p.x, GY - 4, 4); }
        if (eD && p.ground && p.y < GY - 1) p.dropT = 0.25f;

        if (inAim) {
            float a = inAimAng;
            // 조준 보정: 조준선 근처 적에게 살짝 붙음
            float bestD = 0.14f;
            float sx = p.x, sy = p.y - 70;
            for (Guy g : guys) {
                if (g.player || g.dead) continue;
                float ta = (float) Math.atan2((g.y - 60) - sy, g.x - sx);
                float d = Math.abs(angDiff(ta, a));
                if (d < bestD) { bestD = d; a = a + angDiff(ta, a) * 0.7f; }
            }
            p.aim = a;
            p.face = Math.cos(a) >= 0 ? 1 : -1;
            if (p.fireT <= 0) fire(p);
        } else {
            p.aim = p.face > 0 ? 0.05f : PI - 0.05f;
        }

        // 무기 줍기 (맨손이면 자동)
        int it = nearItem();
        boolean autoPick = false; // 기본 권총일 때도 자동으로 줍고 싶으면 true
        if (it >= 0 && (eP || p.weapon == 0 || (p.weapon == 1 && p.ammo < 0 && autoPick))) {
            float[] item = items.get(it);
            dropWeapon(p);
            p.weapon = (int) item[3];
            p.ammo = (int) item[4];
            items.remove(it);
            popText(p.x, p.y - 140, W_NAME[p.weapon] + "!", 0xFFFFFFFF, 26);
        }
    }

    private int nearItem() {
        if (me == null || me.dead) return -1;
        for (int i = 0; i < items.size(); i++) {
            float[] it = items.get(i);
            if (Math.abs(it[0] - me.x) < 50 && Math.abs(it[1] - me.y) < 60) return i;
        }
        return -1;
    }

    private void dropWeapon(Guy g) {
        if (g.weapon == 0) return;
        if (g.player && (g.ammo < 0 || (g.weapon != 5 && g.ammo == 0))) { g.weapon = 0; return; }
        items.add(new float[]{g.x, g.y - 60, -300, g.weapon, g.player ? g.ammo : W_AMMO[g.weapon] / 2 + rnd.nextInt(Math.max(1, W_AMMO[g.weapon] / 2)), rnd.nextFloat() * 6});
        g.weapon = 0;
    }

    // ================= 적 AI =================
    private void think(Guy e, float dt) {
        e.fireT -= dt;
        e.punchT -= dt;
        e.jumpCd -= dt;
        e.kick *= (float) Math.exp(-dt * 18);
        e.hurtT -= dt;
        if (e.y < -10) return; // 낙하 중
        Guy p = me;
        float dx = p.x - e.x, adx = Math.abs(dx);
        e.face = dx > 0 ? 1 : -1;
        boolean melee = e.weapon == 0 || e.weapon == 5;
        float want;
        if (p.dead) want = 0;
        else if (melee) {
            want = adx > 55 ? e.face * 230 : 0;
            if (p.y < e.y - 90 && adx < 260 && e.ground && e.jumpCd <= 0) { e.vy = -1000; e.jumpCd = 1.5f; }
            if (p.y > e.y + 60 && e.ground && e.y < GY - 1) e.dropT = 0.25f;
            e.aim = (float) Math.atan2((p.y - 55) - (e.y - 70), dx);
            if (adx < 75 && Math.abs(p.y - e.y) < 80 && e.fireT <= 0 && e.hurtT <= 0) {
                e.holdT += dt;
                if (e.holdT > 0.22f) { fire(e); e.holdT = 0; e.fireT += 0.4f; }
            } else e.holdT = 0;
        } else {
            e.think -= dt;
            if (e.think <= 0) {
                e.think = 0.8f + rnd.nextFloat() * 1.2f;
                float pref = 260 + rnd.nextFloat() * 220;
                e.wantX = clamp(p.x - e.face * pref, 40, vw - 40);
            }
            float ddx = e.wantX - e.x;
            want = Math.abs(ddx) > 25 ? Math.signum(ddx) * 170 : 0;
            if (e.x < 20 || e.x > vw - 20) want = (e.x < 20 ? 1 : -1) * 170;
            // 조준: 서서히 따라오게
            float ta = (float) Math.atan2((p.y - 60) - (e.y - 70), dx) + e.aimErr;
            float turn = 2.6f * dt;
            float d = angDiff(ta, e.aim);
            e.aim += clamp(d, -turn, turn);
            e.reaction -= dt;
            if (e.reaction <= 0 && e.fireT <= 0 && Math.abs(d) < 0.12f && !p.dead && e.hurtT <= 0) {
                fire(e);
                e.fireT = W_DELAY[e.weapon] * (e.weapon == 2 ? 1.4f : 2.6f) + rnd.nextFloat() * 0.5f;
                if (e.weapon == 2 && rnd.nextFloat() < 0.15f) e.fireT += 1.2f; // 연사 끊기
                e.aimErr = (rnd.nextFloat() - 0.5f) * 0.12f;
            }
        }
        if (e.hurtT > 0) want *= 0.2f;
        e.vx += (want - e.vx) * Math.min(1, dt * 8);
    }

    // ================= 사격 / 근접 =================
    private void fire(Guy g) {
        int w = g.weapon;
        float ca = (float) Math.cos(g.aim), sa = (float) Math.sin(g.aim);
        if (w == 0 || w == 5) {
            g.punchT = 0.2f;
            g.fireT = W_DELAY[w];
            float range = w == 5 ? 85 : 62;
            for (Guy t : guys) {
                if (t == g || t.dead || t.player == g.player) continue;
                float dx = t.x - g.x, dy = (t.y - 55) - (g.y - 65);
                float dist = (float) Math.hypot(dx, dy);
                if (dist < range + 26 && (dx * ca + dy * sa) / Math.max(1, dist) > 0.3f) {
                    hurt(t, W_DMG[w], g.aim, false, w == 5 ? 520 : 300);
                    spark(t.x - g.face * 10, t.y - 70, 6, 0xFFFFFFFF);
                    shake = Math.max(shake, w == 5 ? 10 : 5);
                    hitStop = Math.max(hitStop, 0.06f);
                }
            }
            return;
        }
        if (g.player && g.ammo == 0) {
            popText(g.x, g.y - 140, "탄약 없음 → 권총", 0xFFFFFFFF, 22);
            g.weapon = 1; g.ammo = -1;
            return;
        }
        if (g.player && g.ammo > 0) g.ammo--;
        g.fireT = W_DELAY[w];
        g.kick = W_KICK[w];
        float hx = g.x + g.face * 4 + ca * 34, hy = g.y - 70 + sa * 34;
        float mx = hx + ca * W_LEN[w], my = hy + sa * W_LEN[w];
        for (int i = 0; i < W_PELLET[w]; i++) {
            float a = g.aim + (rnd.nextFloat() - 0.5f) * 2 * W_SPREAD[w];
            if (g.player) hitscan(mx, my, a, W_DMG[w]);
            else {
                float sp = 1500;
                shots.add(new float[]{mx, my, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, W_DMG[w] * 0.35f, 1.5f});
            }
        }
        addP(6, mx, my, 0, 0, 0.05f, w == 3 ? 26 : 18, 0xFFFFE070, g.aim);
        addP(2, hx, hy, -g.face * (60 + rnd.nextFloat() * 80), -200 - rnd.nextFloat() * 150, 1.5f, 3, 0xFFD8B040, rnd.nextFloat() * 6);
        addP(3, mx, my, ca * 40, sa * 40 - 30, 0.4f, 8, 0x88AAAAAA, 0);
        if (g.player) shake = Math.max(shake, w == 3 ? 9 : 3);
    }

    private void hitscan(float x0, float y0, float a, float dmg) {
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
        float bestT = 3000;
        Guy hit = null;
        boolean head = false;
        for (Guy t : guys) {
            if (t.player || t.dead) continue;
            float hx = t.x, hy = t.y - 92;
            float tt = rayCircle(x0, y0, dx, dy, hx, hy, 17);
            if (tt >= 0 && tt < bestT) { bestT = tt; hit = t; head = true; }
            tt = rayCircle(x0, y0, dx, dy, t.x, t.y - 52, 22);
            if (tt >= 0 && tt < bestT) { bestT = tt; hit = t; head = false; }
            tt = rayCircle(x0, y0, dx, dy, t.x, t.y - 18, 15);
            if (tt >= 0 && tt < bestT) { bestT = tt; hit = t; head = false; }
        }
        boolean floor = false;
        if (dy > 0.001f) {
            float tf = (GY - y0) / dy;
            if (tf > 0 && tf < bestT) { bestT = tf; hit = null; floor = true; }
        }
        float ex = x0 + dx * bestT, ey = y0 + dy * bestT;
        addP(0, x0, y0, ex, ey, 0.07f, 2.5f, 0xFFFFF0B0, 0);
        if (hit != null) hurt(hit, dmg, a, head, 230);
        else if (floor) { spark(ex, ey, 4, 0xFFFFD080); addP(3, ex, ey, 0, -40, 0.5f, 6, 0x88777777, 0); }
    }

    private static float rayCircle(float x0, float y0, float dx, float dy, float cx, float cy, float r) {
        float ox = cx - x0, oy = cy - y0;
        float proj = ox * dx + oy * dy;
        if (proj < 0) return -1;
        float d2 = ox * ox + oy * oy - proj * proj;
        if (d2 > r * r) return -1;
        return proj - (float) Math.sqrt(r * r - d2);
    }

    private void updateShots(float dt) {
        for (int i = shots.size() - 1; i >= 0; i--) {
            float[] s = shots.get(i);
            float ox = s[0], oy = s[1];
            s[0] += s[2] * dt;
            s[1] += s[3] * dt;
            s[5] -= dt;
            boolean remove = s[5] <= 0 || s[0] < -50 || s[0] > vw + 50 || s[1] < -100;
            if (s[1] >= GY) { spark(s[0], GY, 3, 0xFFFFD080); remove = true; }
            if (!remove && !me.dead && state == ST_PLAY) {
                float len = (float) Math.hypot(s[0] - ox, s[1] - oy);
                if (len > 0) {
                    float dx = (s[0] - ox) / len, dy = (s[1] - oy) / len;
                    float th = rayCircle(ox, oy, dx, dy, me.x, me.y - 92, 15);
                    float tb = rayCircle(ox, oy, dx, dy, me.x, me.y - 50, 22);
                    float tl = rayCircle(ox, oy, dx, dy, me.x, me.y - 18, 14);
                    float a = (float) Math.atan2(s[3], s[2]);
                    if (th >= 0 && th <= len) { hurt(me, s[4] * 1.5f, a, true, 200); remove = true; }
                    else if ((tb >= 0 && tb <= len) || (tl >= 0 && tl <= len)) { hurt(me, s[4], a, false, 200); remove = true; }
                }
            }
            if (remove) shots.remove(i);
        }
    }

    private void hurt(Guy t, float dmg, float a, boolean head, float force) {
        if (t.dead) return;
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        t.hp -= head ? dmg * 2.5f : dmg;
        t.flash = 0.06f;
        t.hurtT = 0.15f;
        t.vx += ca * force * 0.4f;
        float by = head ? t.y - 92 : t.y - 55;
        blood(t.x, by, ca, sa, head ? 14 : 8);
        if (t.player) { redT = 0.3f; shake = Math.max(shake, 8); }
        else hitStop = Math.max(hitStop, 0.025f);
        if (t.hp <= 0) kill(t, a, head, force);
    }

    private void kill(Guy t, float a, boolean head, float force) {
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
        t.dead = true;
        t.hp = 0;
        t.vx = ca * force * 1.6f + (rnd.nextFloat() - 0.5f) * 80;
        t.vy = Math.min(-250, sa * force) - rnd.nextFloat() * 250;
        t.spin = (ca >= 0 ? 1 : -1) * (5 + rnd.nextFloat() * 6);
        t.ground = false;
        if (head && rnd.nextFloat() < 0.6f) {
            t.headless = true;
            addP(4, t.x, t.y - 92, ca * 500 + (rnd.nextFloat() - 0.5f) * 200, -450 - rnd.nextFloat() * 300, 3.5f, 17, t.color, 0);
            blood(t.x, t.y - 80, 0, -1, 26);
        }
        blood(t.x, t.y - 55, ca, sa, 18);
        if (!t.player) {
            dropWeapon(t);
            kills++;
            streak++;
            streakT = 1.4f;
            shake = Math.max(shake, head ? 12 : 7);
            hitStop = Math.max(hitStop, head ? 0.1f : 0.05f);
            if (head) popText(t.x, t.y - 150, "헤드샷!", 0xFFFFFFFF, 30);
            if (streak == 3) { slowT = 0.9f; banner = "트리플 킬!"; bannerT = 1.0f; }
            else if (streak >= 5 && streak % 5 == 0) { slowT = 1.1f; banner = streak + "연속 처치!!"; bannerT = 1.1f; }
        } else {
            banner = "사망";
            bannerT = 2f;
        }
    }

    // ================= 물리 =================
    private void physics(Guy g, float dt) {
        float prevY = g.y;
        g.vy += G * dt;
        g.dropT -= dt;
        g.flash -= dt;
        if (g.dead) { g.rot += g.spin * dt; if (g.ground) g.vx *= Math.max(0, 1 - dt * 6); }
        g.x += g.vx * dt;
        g.y += g.vy * dt;
        g.ground = false;
        if (g.vy >= 0) {
            if (g.dropT <= 0 && plats != null) {
                for (float[] pl : plats) {
                    if (g.x > pl[0] - 6 && g.x < pl[1] + 6 && prevY <= pl[2] + 1 && g.y >= pl[2]) {
                        g.y = pl[2]; land(g); break;
                    }
                }
            }
            if (g.y >= GY) { g.y = GY; land(g); }
        }
        if (g.player || g.dead) {
            if (g.x < 25) { g.x = 25; if (g.dead) g.vx = -g.vx * 0.3f; }
            if (g.x > vw - 25) { g.x = vw - 25; if (g.dead) g.vx = -g.vx * 0.3f; }
        }
        if (!g.dead && g.ground && Math.abs(g.vx) > 20) g.walkPh += dt * Math.abs(g.vx) * 0.045f;
    }

    private void land(Guy g) {
        if (g.dead && g.vy > 300) {
            g.vy = -g.vy * 0.25f;
            g.spin *= 0.4f;
            blood(g.x, g.y - 10, 0, -1, 4);
            return;
        }
        if (g.dead) {
            g.spin = 0;
            float tgt = Math.round(g.rot / PI - 0.5f) * PI + PI / 2;
            g.rot += (tgt - g.rot) * 0.3f;
        }
        g.vy = 0;
        g.ground = true;
    }

    private void updateItems(float dt) {
        for (float[] it : items) {
            it[2] += G * dt;
            float prev = it[1];
            it[1] += it[2] * dt;
            it[5] += dt * (it[2] != 0 ? 8 : 0);
            boolean landed = false;
            if (it[2] > 0) {
                for (float[] pl : plats)
                    if (it[0] > pl[0] && it[0] < pl[1] && prev <= pl[2] && it[1] >= pl[2]) { it[1] = pl[2]; landed = true; }
                if (it[1] >= GY) { it[1] = GY; landed = true; }
            }
            if (landed) { it[2] = 0; it[5] = 0; }
        }
        while (items.size() > 12) items.remove(0);
    }

    // ================= 이펙트 =================
    private void addP(int type, float x, float y, float vx, float vy, float life, float size, int col, float rot) {
        int i = pNext;
        pNext = (pNext + 1) % PMAX;
        pType[i] = type; pX[i] = x; pY[i] = y; pVX[i] = vx; pVY[i] = vy;
        pLife[i] = life; pMax[i] = life; pSize[i] = size; pCol[i] = col; pRot[i] = rot;
    }

    private void popText(float x, float y, String s, int col, float size) {
        addP(5, x, y, 0, -60, 0.9f, size, col, 0);
        pText[(pNext + PMAX - 1) % PMAX] = s;
    }

    private void blood(float x, float y, float dx, float dy, int n) {
        for (int i = 0; i < n; i++) {
            float sp = 150 + rnd.nextFloat() * 450;
            float a = (float) Math.atan2(dy, dx) + (rnd.nextFloat() - 0.5f) * 1.6f;
            addP(1, x, y, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp - 120, 1.5f, 2.5f + rnd.nextFloat() * 3, C_BLOOD, 0);
        }
    }

    private void spark(float x, float y, int n, int col) {
        for (int i = 0; i < n; i++) {
            float a = rnd.nextFloat() * PI * 2, sp = 200 + rnd.nextFloat() * 500;
            addP(7, x, y, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, 0.15f + rnd.nextFloat() * 0.1f, 2, col, 0);
        }
    }

    private void puff(float x, float y, int n) {
        for (int i = 0; i < n; i++)
            addP(3, x, y, (rnd.nextFloat() - 0.5f) * 160, -rnd.nextFloat() * 60, 0.4f, 7 + rnd.nextFloat() * 5, 0x88888888, 0);
    }

    private void decal(float x, float y, float rx, float ry) {
        dX[dNext] = x; dY[dNext] = y; dRx[dNext] = rx; dRy[dNext] = ry;
        dNext = (dNext + 1) % DMAX;
        if (dCount < DMAX) dCount++;
    }

    private void updateFx(float dt) {
        for (int i = 0; i < PMAX; i++) {
            if (pLife[i] <= 0) continue;
            pLife[i] -= dt;
            int t = pType[i];
            if (t == 0 || t == 6) continue;
            float prevY = pY[i];
            pX[i] += pVX[i] * dt;
            pY[i] += pVY[i] * dt;
            if (t == 1 || t == 2 || t == 4) pVY[i] += G * dt;
            if (t == 3) { pVX[i] *= 0.95f; pVY[i] -= 20 * dt; }
            if (t == 7) { pVX[i] *= 0.9f; pVY[i] *= 0.9f; }
            if (t == 2 || t == 4) pRot[i] += dt * (t == 4 ? 10 : 15);
            if (t == 1 || t == 2 || t == 4) {
                float floorY = GY;
                if (plats != null) for (float[] pl : plats)
                    if (pX[i] > pl[0] && pX[i] < pl[1] && prevY <= pl[2] && pY[i] >= pl[2]) floorY = pl[2];
                if (pY[i] >= floorY && prevY <= floorY + 2) {
                    pY[i] = floorY;
                    if (t == 1) { decal(pX[i], floorY + 1, pSize[i] * (2 + rnd.nextFloat() * 2), pSize[i] * 0.7f); pLife[i] = 0; }
                    else if (Math.abs(pVY[i]) > 120) { pVY[i] = -pVY[i] * 0.35f; pVX[i] *= 0.6f; }
                    else { pVY[i] = 0; pVX[i] *= 0.8f; }
                }
                if ((pX[i] < 4 || pX[i] > vw - 4) && t == 1) { decal(pX[i] < 4 ? 2 : vw - 2, pY[i], pSize[i] * 0.8f, pSize[i] * 2); pLife[i] = 0; }
            }
        }
    }

    // ================= 렌더 =================
    private void render(Canvas c) {
        c.save();
        c.scale(sc, sc);
        float shx = (rnd.nextFloat() - 0.5f) * shake, shy = (rnd.nextFloat() - 0.5f) * shake;
        c.save();
        c.translate(shx, shy);
        drawArena(c);

        // 핏자국
        fill.setColor(C_DECAL);
        for (int i = 0; i < dCount; i++) c.drawOval(dX[i] - dRx[i], dY[i] - dRy[i], dX[i] + dRx[i], dY[i] + dRy[i], fill);

        // 무기 아이템
        for (float[] it : items) {
            c.save();
            c.translate(it[0], it[1] - 6);
            c.rotate(it[5] * 57.3f);
            drawGun(c, (int) it[3], false);
            c.restore();
            if (state == ST_PLAY && me != null && !me.dead && Math.abs(it[0] - me.x) < 50 && Math.abs(it[1] - me.y) < 60) {
                text.setColor(0xFFFFFFFF);
                text.setTextSize(18);
                c.drawText(W_NAME[(int) it[3]], it[0], it[1] - 26, text);
            }
        }

        for (Guy g : guys) if (g.dead) drawGuy(c, g);
        for (Guy g : guys) if (!g.dead && !g.player) drawGuy(c, g);
        if (me != null && state != ST_TITLE) drawGuy(c, me);

        // 적 총알
        line.setColor(0xFFFFC060);
        line.setStrokeWidth(3);
        for (float[] s : shots) c.drawLine(s[0], s[1], s[0] - s[2] * 0.018f, s[1] - s[3] * 0.018f, line);

        drawParticles(c);
        c.restore();

        if (redT > 0) {
            line.setColor(Color.argb((int) (clamp01(redT * 3) * 170), 200, 0, 0));
            line.setStrokeWidth(36);
            c.drawRect(0, 0, vw, VH, line);
        }
        if (state == ST_TITLE) drawTitle(c);
        else {
            drawHud(c);
            if (state == ST_PLAY) drawSticks(c);
            else drawOver(c);
        }
        c.restore();
    }

    private void drawArena(Canvas c) {
        c.drawColor(C_WALL);
        // 벽 패널
        fill.setColor(C_PANEL);
        for (float x = 30; x < vw; x += 220) c.drawRect(x, 60, x + 180, GY - 40, fill);
        // 배관
        fill.setColor(0xFF353535);
        c.drawRect(0, 40, vw, 56, fill);
        c.drawRect(0, 72, vw, 80, fill);
        // 경고 줄무늬
        for (float x = 0; x < vw; x += 40) {
            fill.setColor(((int) (x / 40) & 1) == 0 ? 0xFF6B5A1E : 0xFF2A2A2A);
            c.drawRect(x, GY - 26, x + 40, GY - 14, fill);
        }
        // 천장 해치
        fill.setColor(0xFF2A2A2A);
        c.drawRect(vw * 0.44f, 0, vw * 0.56f, 26, fill);
        // 양쪽 출입문
        fill.setColor(0xFF1E1E1E);
        c.drawRect(0, GY - 150, 34, GY, fill);
        c.drawRect(vw - 34, GY - 150, vw, GY, fill);
        // 바닥
        fill.setColor(C_FLOOR);
        c.drawRect(0, GY, vw, VH, fill);
        line.setColor(0xFF111111);
        line.setStrokeWidth(4);
        c.drawLine(0, GY, vw, GY, line);
        // 발판
        if (plats != null) for (float[] pl : plats) {
            fill.setColor(C_PLAT);
            c.drawRect(pl[0], pl[2], pl[1], pl[2] + 16, fill);
            line.setStrokeWidth(3);
            c.drawRect(pl[0], pl[2], pl[1], pl[2] + 16, line);
            line.setStrokeWidth(4);
            c.drawLine(pl[0] + 20, pl[2] + 16, pl[0] + 20, pl[2] + 60, line);
            c.drawLine(pl[1] - 20, pl[2] + 16, pl[1] - 20, pl[2] + 60, line);
        }
    }

    /** 둥근 머리 + 몸통 + 떠 있는 손발 캐릭터 */
    private void drawGuy(Canvas c, Guy g) {
        int col = g.flash > 0 ? 0xFFFFFFFF : g.color;
        c.save();
        float pivotY = g.y - 45;
        if (g.dead) {
            c.translate(0, 30 * Math.abs((float) Math.sin(g.rot))); // 누우면 바닥에 붙게
            c.rotate(g.rot * 57.3f, g.x, pivotY);
        }
        float moving = g.ground && Math.abs(g.vx) > 20 && !g.dead ? 1 : 0;
        float ph = g.walkPh;
        float bob = moving * Math.abs((float) Math.sin(ph)) * 3;
        float lean = g.dead ? 0 : clamp(g.vx / 340f, -1, 1) * 0.12f;
        float bx = g.x, by = g.y - 54 - bob;

        // 발
        float f1x, f1y, f2x, f2y;
        if (g.dead) { f1x = g.x - 9; f2x = g.x + 9; f1y = f2y = g.y - 6; }
        else if (!g.ground) { f1x = g.x - 10; f2x = g.x + 12; f1y = g.y - 16; f2y = g.y - 10; }
        else if (moving > 0) {
            f1x = g.x + (float) Math.sin(ph) * 15; f1y = g.y - 5 - Math.max(0, (float) Math.cos(ph)) * 8;
            f2x = g.x - (float) Math.sin(ph) * 15; f2y = g.y - 5 - Math.max(0, -(float) Math.cos(ph)) * 8;
        } else { f1x = g.x - 11; f2x = g.x + 11; f1y = f2y = g.y - 5; }
        foot(c, f1x, f1y, g.face, col);
        foot(c, f2x, f2y, g.face, col);

        // 몸통
        c.save();
        c.rotate(lean * 57.3f, bx, by + 20);
        fill.setColor(col);
        c.drawOval(bx - 15, by - 25, bx + 15, by + 25, fill);
        line.setColor(C_OUT);
        line.setStrokeWidth(3);
        c.drawOval(bx - 15, by - 25, bx + 15, by + 25, line);
        c.restore();

        // 머리
        if (!g.headless) {
            float hx = bx + lean * 30, hy = by - 40;
            fill.setColor(col);
            c.drawCircle(hx, hy, 17, fill);
            c.drawCircle(hx, hy, 17, line);
            if (g.player) {
                fill.setColor(C_BAND);
                c.drawRect(hx - 16, hy - 8, hx + 16, hy - 1, fill);
                line.setColor(C_BAND);
                line.setStrokeWidth(4);
                float w = (float) Math.sin(time * 14) * 4;
                c.drawLine(hx - g.face * 15, hy - 5, hx - g.face * 30, hy + 2 + w, line);
                c.drawLine(hx - g.face * 15, hy - 5, hx - g.face * 27, hy + 10 - w, line);
                line.setColor(C_OUT);
                line.setStrokeWidth(3);
            } else {
                // 적: 검은 고글
                fill.setColor(0xFF111111);
                c.drawRect(hx + g.face * 2 - 10, hy - 5, hx + g.face * 2 + 12, hy + 2, fill);
            }
            if (g.dead) { // 엑스 눈
                line.setStrokeWidth(2);
                c.drawLine(hx + g.face * 4 - 4, hy - 4, hx + g.face * 4 + 4, hy + 4, line);
                c.drawLine(hx + g.face * 4 + 4, hy - 4, hx + g.face * 4 - 4, hy + 4, line);
                line.setStrokeWidth(3);
            }
        } else {
            fill.setColor(C_BLOOD);
            c.drawCircle(bx, by - 26, 8, fill);
        }

        // 손 + 무기
        float sx = bx + g.face * 4, sy = by - 14;
        float ca = (float) Math.cos(g.aim), sa = (float) Math.sin(g.aim);
        if (g.dead) {
            hand(c, bx - 20, by - 8, col);
            hand(c, bx + 20, by - 4, col);
        } else if (g.weapon >= 1 && g.weapon <= 4) {
            float k = g.kick;
            float h1 = 30 - k, h2 = 16 - k * 0.6f;
            float hx = sx + ca * h1, hy = sy + sa * h1;
            if (g.weapon == 1) hand(c, bx - g.face * 18, by + 6 + bob, col);
            c.save();
            c.translate(hx, hy);
            c.rotate(g.aim * 57.3f);
            if (ca < 0) c.scale(1, -1);
            drawGun(c, g.weapon, true);
            c.restore();
            hand(c, hx, hy, col);
            if (g.weapon != 1) hand(c, sx + ca * (h1 + W_LEN[g.weapon] * 0.45f) - sa * 4, sy + sa * (h1 + W_LEN[g.weapon] * 0.45f) + ca * 4, col);
            else hand(c, sx + ca * h2, sy + sa * h2 + 4, col);
        } else if (g.weapon == 5) {
            float swing = g.punchT > 0 ? 1 - g.punchT / 0.2f : 0;
            float base = g.face > 0 ? -2.2f : -PI + 2.2f;
            float a = g.punchT > 0 ? base + g.face * (swing * 3.0f) : base;
            float hx = sx + g.face * 10, hy = sy + 2;
            line.setColor(0xFF6B4A2A);
            line.setStrokeWidth(8);
            c.drawLine(hx, hy, hx + (float) Math.cos(a) * 62, hy + (float) Math.sin(a) * 62, line);
            line.setColor(C_OUT);
            line.setStrokeWidth(3);
            hand(c, hx, hy, col);
            hand(c, hx - g.face * 8, hy + 6, col);
        } else {
            float p = g.punchT > 0 ? (float) Math.sin((1 - g.punchT / 0.2f) * PI) : 0;
            float r = 16 + p * 36;
            hand(c, sx + ca * r, sy + sa * r, col);
            hand(c, bx - g.face * 16 + (float) Math.sin(ph) * 6 * moving, by + 4, col);
        }
        c.restore();
    }

    private void foot(Canvas c, float x, float y, int face, int col) {
        fill.setColor(col);
        c.drawOval(x - 9 + face * 2, y - 5, x + 9 + face * 2, y + 5, fill);
        line.setColor(C_OUT);
        line.setStrokeWidth(2.5f);
        c.drawOval(x - 9 + face * 2, y - 5, x + 9 + face * 2, y + 5, line);
    }

    private void hand(Canvas c, float x, float y, int col) {
        fill.setColor(col);
        c.drawCircle(x, y, 6.5f, fill);
        line.setColor(C_OUT);
        line.setStrokeWidth(2.5f);
        c.drawCircle(x, y, 6.5f, line);
    }

    /** 원점 = 손잡이, +x 방향 = 총구 */
    private void drawGun(Canvas c, int w, boolean held) {
        fill.setColor(0xFF1C1C1C);
        switch (w) {
            case 1: c.drawRect(-4, -6, 22, 0, fill); c.drawRect(-3, -1, 4, 9, fill); break;
            case 2: c.drawRect(-10, -7, 28, 0, fill); c.drawRect(4, -1, 10, 13, fill); c.drawRect(28, -5, 34, -2, fill); c.drawRect(-18, -5, -10, -1, fill); break;
            case 3: c.drawRect(-20, -6, 44, 0, fill); fill.setColor(0xFF5A3A20); c.drawRect(-26, -6, -12, 2, fill); c.drawRect(12, 0, 28, 5, fill); break;
            case 4: c.drawRect(-24, -6, 46, -1, fill); c.drawRect(46, -5, 60, -3, fill); c.drawRect(0, -12, 18, -8, fill); c.drawRect(-6, -1, 0, 8, fill); break;
            case 5:
                line.setColor(0xFF6B4A2A);
                line.setStrokeWidth(8);
                c.drawLine(-20, 0, 40, 0, line);
                break;
        }
    }

    private void drawParticles(Canvas c) {
        for (int i = 0; i < PMAX; i++) {
            if (pLife[i] <= 0) continue;
            float f = pLife[i] / pMax[i];
            switch (pType[i]) {
                case 0:
                    line.setColor(pCol[i]);
                    line.setAlpha((int) (f * 255));
                    line.setStrokeWidth(pSize[i]);
                    c.drawLine(pX[i], pY[i], pVX[i], pVY[i], line);
                    break;
                case 1:
                    fill.setColor(pCol[i]);
                    c.drawCircle(pX[i], pY[i], pSize[i], fill);
                    break;
                case 2:
                    c.save();
                    c.rotate(pRot[i] * 57.3f, pX[i], pY[i]);
                    fill.setColor(pCol[i]);
                    c.drawRect(pX[i] - 4, pY[i] - 1.5f, pX[i] + 4, pY[i] + 1.5f, fill);
                    c.restore();
                    break;
                case 3:
                    fill.setColor(pCol[i]);
                    fill.setAlpha((int) (f * 120));
                    c.drawCircle(pX[i], pY[i], pSize[i] * (2 - f), fill);
                    break;
                case 4:
                    fill.setColor(pCol[i]);
                    c.drawCircle(pX[i], pY[i], pSize[i], fill);
                    line.setColor(C_OUT);
                    line.setStrokeWidth(3);
                    c.drawCircle(pX[i], pY[i], pSize[i], line);
                    fill.setColor(0xFF111111);
                    c.save();
                    c.rotate(pRot[i] * 57.3f, pX[i], pY[i]);
                    c.drawRect(pX[i] - 9, pY[i] - 4, pX[i] + 11, pY[i] + 3, fill);
                    c.restore();
                    break;
                case 5:
                    text.setTextSize(pSize[i]);
                    text.setStyle(Paint.Style.STROKE);
                    text.setStrokeWidth(5);
                    text.setColor(0xFF000000);
                    text.setAlpha((int) (clamp01(f * 2) * 255));
                    c.drawText(pText[i] == null ? "" : pText[i], pX[i], pY[i], text);
                    text.setStyle(Paint.Style.FILL);
                    text.setColor(pCol[i]);
                    text.setAlpha((int) (clamp01(f * 2) * 255));
                    c.drawText(pText[i] == null ? "" : pText[i], pX[i], pY[i], text);
                    break;
                case 6: {
                    c.save();
                    c.translate(pX[i], pY[i]);
                    c.rotate(pRot[i] * 57.3f);
                    path.reset();
                    float s = pSize[i];
                    path.moveTo(0, -s * 0.35f);
                    path.lineTo(s * 1.6f, 0);
                    path.lineTo(0, s * 0.35f);
                    path.lineTo(s * 0.3f, 0);
                    path.close();
                    fill.setColor(pCol[i]);
                    c.drawPath(path, fill);
                    fill.setColor(0xFFFFFFFF);
                    c.drawCircle(s * 0.2f, 0, s * 0.3f, fill);
                    c.restore();
                    break;
                }
                case 7:
                    line.setColor(pCol[i]);
                    line.setAlpha((int) (f * 255));
                    line.setStrokeWidth(pSize[i]);
                    c.drawLine(pX[i], pY[i], pX[i] - pVX[i] * 0.02f, pY[i] - pVY[i] * 0.02f, line);
                    break;
            }
        }
        line.setAlpha(255);
        fill.setAlpha(255);
        text.setAlpha(255);
    }

    private void outlined(Canvas c, String s, float x, float y, float size, int col) {
        text.setTextSize(size);
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeWidth(size * 0.14f + 2);
        text.setColor(0xFF000000);
        c.drawText(s, x, y, text);
        text.setStyle(Paint.Style.FILL);
        text.setColor(col);
        c.drawText(s, x, y, text);
    }

    private void drawHud(Canvas c) {
        if (me == null) return;
        // 체력
        fill.setColor(0xAA000000);
        c.drawRect(24, 22, 284, 46, fill);
        fill.setColor(0xFFB01010);
        c.drawRect(27, 25, 27 + 254 * clamp01(me.hp / me.maxHp), 43, fill);
        text.setTextAlign(Paint.Align.LEFT);
        outlined(c, "HP", 292, 42, 20, 0xFFFFFFFF);
        // 무기
        text.setTextAlign(Paint.Align.RIGHT);
        String ammo = me.weapon >= 1 && me.weapon <= 4 ? (me.ammo < 0 ? "  ∞" : "  " + me.ammo) : "";
        outlined(c, W_NAME[me.weapon] + ammo, vw - 24, 44, 28, 0xFFFFFFFF);
        // 웨이브 / 처치
        text.setTextAlign(Paint.Align.CENTER);
        outlined(c, "WAVE " + wave + "   처치 " + kills, vw / 2, 44, 26, 0xFFFFFFFF);
        if (bannerT > 0) {
            float a = clamp01(bannerT * 3);
            fill.setColor(Color.argb((int) (a * 170), 0, 0, 0));
            c.drawRect(0, 300, vw, 370, fill);
            text.setAlpha((int) (a * 255));
            outlined(c, banner, vw / 2, 350, 46, 0xFFFFFFFF);
            text.setAlpha(255);
        }
    }

    private void drawSticks(Canvas c) {
        // 이동 스틱
        if (moveId >= 0) stick(c, mOx, mOy, mOx + inMoveX * STICK_R, mOy + inMoveY * STICK_R, 0x55FFFFFF);
        else ghost(c, 150, 600, "이동 · 위로 밀면 점프");
        // 조준 스틱
        if (aimId >= 0) {
            float dx = aX - aOx, dy = aY - aOy, len = Math.max(1, (float) Math.hypot(dx, dy));
            float k = Math.min(1, len / STICK_R);
            stick(c, aOx, aOy, aOx + dx / len * k * STICK_R, aOy + dy / len * k * STICK_R, 0x55FF5050);
        } else ghost(c, vw - 150, 600, "드래그해서 조준 · 사격");
        // 줍기 버튼
        if (nearItem() >= 0) {
            fill.setColor(0xAA000000);
            c.drawCircle(bPick[0], bPick[1], bPick[2], fill);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(3);
            c.drawCircle(bPick[0], bPick[1], bPick[2], line);
            text.setStyle(Paint.Style.FILL);
            text.setColor(0xFFFFFFFF);
            text.setTextSize(22);
            c.drawText("줍기", bPick[0], bPick[1] + 8, text);
        }
    }

    private void stick(Canvas c, float ox, float oy, float kx, float ky, int col) {
        line.setColor(col);
        line.setStrokeWidth(4);
        c.drawCircle(ox, oy, STICK_R, line);
        fill.setColor(col);
        c.drawCircle(kx, ky, 34, fill);
    }

    private void ghost(Canvas c, float x, float y, String label) {
        line.setColor(0x33FFFFFF);
        line.setStrokeWidth(3);
        c.drawCircle(x, y, STICK_R, line);
        text.setStyle(Paint.Style.FILL);
        text.setColor(0x66FFFFFF);
        text.setTextSize(16);
        c.drawText(label, x, y + STICK_R + 26, text);
    }

    private void drawTitle(Canvas c) {
        fill.setColor(0x88000000);
        c.drawRect(0, 0, vw, VH, fill);
        text.setTextAlign(Paint.Align.CENTER);
        outlined(c, "블러드 아레나", vw / 2, 200, 100, 0xFFE0E0E0);
        outlined(c, "끝없이 몰려오는 놈들을 쓸어버려라", vw / 2, 255, 28, C_BAND);
        outlined(c, "왼쪽 드래그 : 이동   (위로 = 점프, 아래로 = 발판 내려가기)", vw / 2, 360, 22, 0xFFFFFFFF);
        outlined(c, "오른쪽 드래그 : 그 방향으로 조준하며 사격", vw / 2, 395, 22, 0xFFFFFFFF);
        outlined(c, "죽은 적이 떨군 무기는 줍기 버튼으로 바꿔 들기", vw / 2, 430, 22, 0xFFFFFFFF);
        if (((int) (time * 2) & 1) == 0) outlined(c, "터치해서 시작", vw / 2, 540, 34, 0xFFFFFFFF);
        if (best > 0) outlined(c, "최고 기록 : WAVE " + best, vw / 2, 590, 20, 0xFFAAAAAA);
    }

    private void drawOver(Canvas c) {
        fill.setColor(Color.argb((int) (clamp01(stateT) * 150), 0, 0, 0));
        c.drawRect(0, 0, vw, VH, fill);
        text.setTextAlign(Paint.Align.CENTER);
        outlined(c, "사망", vw / 2, 300, 110, C_BAND);
        outlined(c, "WAVE " + wave + "  ·  " + kills + "명 처치", vw / 2, 370, 30, 0xFFFFFFFF);
        if (stateT > 1.5f && ((int) (time * 2) & 1) == 0) outlined(c, "터치해서 재시작", vw / 2, 450, 28, 0xFFFFFFFF);
    }

    // ================= 유틸 =================
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float clamp01(float v) { return clamp(v, 0, 1); }
    private static float angDiff(float a, float b) {
        float d = a - b;
        while (d > PI) d -= 2 * PI;
        while (d < -PI) d += 2 * PI;
        return d;
    }
}
