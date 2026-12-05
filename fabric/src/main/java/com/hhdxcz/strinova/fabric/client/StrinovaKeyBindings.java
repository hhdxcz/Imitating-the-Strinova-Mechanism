package com.hhdxcz.strinova.fabric.client;

import com.hhdxcz.strinova.StrinovaMod;
import com.hhdxcz.strinova.client.StrinovaGrowthScreen;
import com.hhdxcz.strinova.net.StrinovaNetwork;
import com.hhdxcz.strinova.paper.StrinovaWallBlacklist;
import com.hhdxcz.strinova.paper.WaPaperState;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpClientState;
import com.hhdxcz.strinova.gameplay.StrinovaAirJumpSettings;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class StrinovaKeyBindings {

    private static KeyMapping stringifyKey;
    private static KeyMapping wallKey;
    private static KeyMapping growthKey;
    private static KeyMapping growthAltKey;
    private static KeyMapping changeAgentKey;
    private static KeyMapping skillQKey;
    private static KeyMapping skillXKey;
    private static KeyMapping skillCKey;
    private static String wallKeyName = "key.keyboard.r";
    private static boolean lastCtrlDown;
    private static boolean lastFly;
    private static boolean flyLock;
    private static boolean lastJumpDown;
    private static boolean lastGrounded;
    private static boolean lastWallDown;
    private static boolean airJumpArmed;
    private static int clientAirJumpsUsed;
    private static boolean strinova$clearPaperAfterFly;
    private static boolean strinova$flyUsedInAir;

    private StrinovaKeyBindings() {
    }

    public static void register() {
        stringifyKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.stringify",
                GLFW.GLFW_KEY_LEFT_CONTROL,
                "key.categories.strinova"
        ));
        wallKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.wall",
                GLFW.GLFW_KEY_R,
                "key.categories.strinova"
        ));
        wallKeyName = "key.keyboard.r";

        // B 键：打开弦能增幅网络（成长/加点）界面。⁠​‌​​​‍​‌​​‍​​​‍‍‌‍​​‌‍‌‌​‌‌‌‌‌​‍​‌‌‍​‍‍‍‍​​​‌‍‌‍​​‌‌‌​‌​​​‍‌​‍‍​‍​​​‌‌‌‌‌​​​‌‍​​​​​‍‌​​​‌​​‍‍‌‌‌​‌‍‍​​​‌​‌‍‌​‌‌‌​‍​‌‌​‍‍​‌‌‌​‌​​‍​‍​⁡
        // 与 TACZ 的 G/B「切换开火模式」冲突时，默认在手持 TACZ 枪械时把 B 让给 TACZ（可在配置里关闭该让位）。
        growthKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.growth",
                GLFW.GLFW_KEY_B,
                "key.categories.strinova"
        ));
        // J 键：增幅网络备用键（手持 TACZ 枪械时 B 让给开火模式，用 J 打开增幅网络）
        growthAltKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.growth_alt",
                GLFW.GLFW_KEY_J,
                "key.categories.strinova"
        ));
        // H 键：对局中更换角色（锁定后下一回合生效）
        changeAgentKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.change_agent",
                GLFW.GLFW_KEY_H,
                "key.categories.strinova"
        ));
        // Q/X/C：战术/绝招/主动技能（默认键位对齐 HUD；Q 与原版丢弃物品冲突，可在按键设置里改）
        skillQKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.skill_q",
                GLFW.GLFW_KEY_Q,
                "key.categories.strinova"
        ));
        skillXKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.skill_x",
                GLFW.GLFW_KEY_X,
                "key.categories.strinova"
        ));
        skillCKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.strinova.skill_c",
                GLFW.GLFW_KEY_C,
                "key.categories.strinova"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(StrinovaKeyBindings::onClientTick);
    }

    public static boolean rebindWallKey(String rawKey) {
        if (wallKey == null) {
            return false;
        }
        InputConstants.Key key = parseKey(rawKey);
        if (key == InputConstants.UNKNOWN) {
            return false;
        }
        wallKey.setKey(key);
        wallKeyName = key.getName();
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        return true;
    }

    public static String getWallKeyName() {
        return wallKeyName;
    }

    private static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            return;
        }
        // 模组未启用时跳过所有按键逻辑（服务端可能下发禁用状态）
        if (!StrinovaMod.isEnabled()) {
            return;
        }
        // B 键：打开弦能增幅网络（成长/加点）界面。
        // 手持 TACZ 枪械时默认把 B 让给 TACZ 的「切换开火模式」，避免枪械卡在保险状态；
        // 可在配置「兼容参数 → B 键让位给 TACZ」里关闭该让位。
        if (growthKey != null) {
            while (growthKey.consumeClick()) {
                if (client.screen != null) {
                    continue;
                }
                if (com.hhdxcz.strinova.config.StrinovaCommonConfig.isGrowthKeyYieldToTacz()
                        && strinova$isHoldingTaczGun(client.player)) {
                    com.hhdxcz.strinova.client.StrinovaClientNotices.notifyTaczBKey();
                    continue;
                }
                client.setScreen(new StrinovaGrowthScreen(client.screen));
            }
        }
        // J 键：增幅网络备用键（不受 TACZ 让位影响）
        if (growthAltKey != null) {
            while (growthAltKey.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(new StrinovaGrowthScreen(client.screen));
                }
            }
        }
        // H 键：对局中更换角色（下回合生效）
        if (changeAgentKey != null) {
            while (changeAgentKey.consumeClick()) {
                com.hhdxcz.strinova.client.StrinovaMatchClientFlow.tryOpenChangeAgent(client);
            }
        }
        // Q/X/C：释放技能（服务端校验冷却/绝招点/角色）
        if (client.screen == null) {
            if (skillQKey != null) {
                while (skillQKey.consumeClick()) {
                    StrinovaNetwork.sendCastSkill(0);
                }
            }
            if (skillXKey != null) {
                while (skillXKey.consumeClick()) {
                    StrinovaNetwork.sendCastSkill(1);
                }
            }
            if (skillCKey != null) {
                while (skillCKey.consumeClick()) {
                    StrinovaNetwork.sendCastSkill(2);
                }
            }
        }
        var player = client.player;
        var playerId = player.getUUID();

        boolean ctrlDown = client.screen == null && stringifyKey != null
                && (stringifyKey.isDown() || InputConstants.isKeyDown(client.getWindow().getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL));
        boolean jumpDown = client.options.keyJump.isDown();
        boolean grounded = player.onGround() || player.isInWater() || player.isInLava();
        boolean wallDown = wallKey != null && wallKey.isDown();
        if (wallDown && strinova$isHoldingTaczGun(player)) {
            wallDown = false;
        }

        if (strinova$shouldSkipInputsForCompat(client)) {
            lastCtrlDown = ctrlDown;
            lastJumpDown = jumpDown;
            lastGrounded = grounded;
            lastWallDown = wallDown;
            return;
        }

        boolean justPressed = ctrlDown && !lastCtrlDown;

        boolean isFly = WaPaperState.isFly(playerId);

        if (isFly && (player.onGround() || player.isInWater() || player.isInLava())) {
            WaPaperState.setFly(playerId, false);
            StrinovaNetwork.sendFly(false);
            isFly = false;
            strinova$flyUsedInAir = false;
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            strinova$onFlyEnded(playerId);
        }

        if (!WaPaperState.isWall(playerId) && WaPaperState.isCtrlPaper(playerId) && (player.isInWater() || player.isInLava())) {
            WaPaperState.setPaper(playerId, false);
            StrinovaNetwork.sendPaper(false);
        }

        boolean jumpPressed = jumpDown && !lastJumpDown;

        if (grounded) {
            airJumpArmed = false;
            clientAirJumpsUsed = 0;
            strinova$flyUsedInAir = false;
        } else {
            if (lastGrounded) {
                airJumpArmed = false;
            }
            if (!jumpDown) {
                airJumpArmed = true;
            }
            int maxExtra = StrinovaAirJumpClientState.getExtraJumps(playerId);
            boolean infinite = maxExtra == StrinovaAirJumpSettings.INFINITE_EXTRA_JUMPS;
            if (jumpPressed && airJumpArmed && (infinite || clientAirJumpsUsed < maxExtra) && !isFly && !WaPaperState.isWall(playerId) && !player.isFallFlying()) {
                applyClientDoubleJump(player);
                StrinovaNetwork.sendDoubleJump();
                airJumpArmed = false;
                if (!infinite) {
                    clientAirJumpsUsed++;
                }
            }
        }

        lastGrounded = grounded;
        lastJumpDown = jumpDown;

        boolean wallPressed = wallDown && !lastWallDown;

        if (justPressed) {
            boolean inAir = !player.onGround() && !player.isInWater() && !player.isInLava();
            if (!isFly && inAir && !strinova$flyUsedInAir) {
                Vec3 look = player.getViewVector(1.0F);
                double fx = look.x;
                double fz = look.z;
                double lenSq = fx * fx + fz * fz;
                if (lenSq > 1.0E-4D) {
                    double speed = 0.35D;
                    double scale = speed / Math.sqrt(lenSq);
                    fx *= scale;
                    fz *= scale;
                    Vec3 motion = player.getDeltaMovement();
                    player.setDeltaMovement(fx, motion.y, fz);
                }
                WaPaperState.setFly(playerId, true);
                StrinovaNetwork.sendFly(true);
                isFly = true;
                strinova$flyUsedInAir = true;
                strinova$clearPaperAfterFly = WaPaperState.isCtrlPaper(playerId);
            } else if (isFly) {
                WaPaperState.setFly(playerId, false);
                StrinovaNetwork.sendFly(false);
                isFly = false;
                strinova$flyUsedInAir = false;
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(0.0D, motion.y, 0.0D);
                strinova$onFlyEnded(playerId);
            } else {
                if (!WaPaperState.isWall(playerId)) {
                    boolean ctrlPaper = WaPaperState.isCtrlPaper(playerId);
                    boolean next = !ctrlPaper;
                    if (next && (player.isInWater() || player.isInLava())) {
                        WaPaperState.setPaper(playerId, false);
                        StrinovaNetwork.sendPaper(false);
                    } else {
                        WaPaperState.setPaper(playerId, next);
                        StrinovaNetwork.sendPaper(next);
                    }
                }
            }
        }

        lastCtrlDown = ctrlDown;
        lastFly = isFly;
        lastWallDown = wallDown;

        if (wallPressed) {
            boolean walling = WaPaperState.isWall(playerId);
            boolean nearWall = !walling && hasSolidWallInFront(player, player.getDirection());
            if (nearWall && !walling) {
                if (isFly) {
                    WaPaperState.setFly(playerId, false);
                    StrinovaNetwork.sendFly(false);
                    Vec3 motion = player.getDeltaMovement();
                    player.setDeltaMovement(0.0D, motion.y, 0.0D);
                    lastFly = false;
                    strinova$onFlyEnded(playerId);
                }
                Direction dir = player.getDirection();
                boolean synced = false;
                if (dir.getAxis().isHorizontal()) {
                    if (dir.getAxis() == Direction.Axis.X) {
                        double base = Math.floor(player.getX());
                        double gap = WaPaperState.WALL_GAP;
                        double value = dir == Direction.EAST ? base + 1.0D + gap : base - gap;
                        WaPaperState.setWall(playerId, true);
                        WaPaperState.setWallAnchorY(playerId, player.getY());
                        WaPaperState.setWallPlane(playerId, true, value);
                        StrinovaNetwork.sendWall(true, true, value, player.getY());
                        synced = true;
                    } else {
                        double base = Math.floor(player.getZ());
                        double gap = WaPaperState.WALL_GAP;
                        double value = dir == Direction.SOUTH ? base + 1.0D + gap : base - gap;
                        WaPaperState.setWall(playerId, true);
                        WaPaperState.setWallAnchorY(playerId, player.getY());
                        WaPaperState.setWallPlane(playerId, false, value);
                        StrinovaNetwork.sendWall(true, false, value, player.getY());
                        synced = true;
                    }
                }
                if (!synced) {
                    WaPaperState.setWall(playerId, false);
                    StrinovaNetwork.sendWallOff();
                }
            } else if (walling) {
                WaPaperState.setWall(playerId, false);
                StrinovaNetwork.sendWallOff();
                if (WaPaperState.isCtrlPaper(playerId)) {
                    WaPaperState.setPaper(playerId, false);
                    StrinovaNetwork.sendPaper(false);
                }
                if (WaPaperState.isFly(playerId)) {
                    WaPaperState.setFly(playerId, false);
                    StrinovaNetwork.sendFly(false);
                    strinova$onFlyEnded(playerId);
                }
            }
        }

        if (WaPaperState.isWall(playerId)) {
            boolean wDown = client.options.keyUp.isDown();
            boolean sDown = client.options.keyDown.isDown();
            if (wDown != sDown) {
                WaPaperState.setWallFrontToCamera(playerId, wDown);
            }
        }

        // 飘飞触发改为：空中按下 Ctrl 即进入飘飞，落地或进液体自动结束
    }
    
    private static void strinova$onFlyEnded(java.util.UUID playerId) {
        if (playerId == null) {
            strinova$clearPaperAfterFly = false;
            return;
        }
        if (strinova$clearPaperAfterFly && WaPaperState.isCtrlPaper(playerId)) {
            WaPaperState.setPaper(playerId, false);
            StrinovaNetwork.sendPaper(false);
        }
        strinova$clearPaperAfterFly = false;
    }

    private static boolean strinova$isHoldingTaczGun(net.minecraft.client.player.LocalPlayer player) {
        if (player == null) {
            return false;
        }
        var stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return false;
        }
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        // 兼容所有 TACZ 枪械物品（旧版只匹配 modern_kinetic_gun，自定义枪械 id 会漏判）
        return id != null && "tacz".equals(id.getNamespace())
                && id.getPath() != null && id.getPath().contains("gun");
    }

    private static boolean strinova$shouldSkipInputsForCompat(Minecraft client) {
        if (client == null) {
            return false;
        }
        if (client.screen == null) {
            return false;
        }
        String name = client.screen.getClass().getName();
        if (name == null) {
            return false;
        }
        String s = name.toLowerCase(Locale.ROOT);
        return s.contains("xaero") || s.contains("xfox");
    }

    private static boolean hasSolidWallInFront(net.minecraft.client.player.LocalPlayer player, Direction dir) {
        if (player == null || dir == null || !dir.getAxis().isHorizontal()) {
            return false;
        }
        Level level = player.level();
        if (level == null) {
            return false;
        }
        // 使用玩家身体中心高度来获取 BlockPos，避免因轻微下沉（Y < 整数位）导致误判地面为前方墙壁
        BlockPos base = BlockPos.containing(player.getX(), player.getY() + 0.5D, player.getZ());
        BlockPos front = base.relative(dir);
        return isSolid(level, front) || isSolid(level, front.above());
    }

    private static boolean isSolid(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        if (StrinovaWallBlacklist.isBlockedClient(level, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    private static InputConstants.Key parseKey(String rawKey) {
        if (rawKey == null) {
            return InputConstants.UNKNOWN;
        }
        String s = rawKey.trim();
        if (s.isEmpty()) {
            return InputConstants.UNKNOWN;
        }
        if ("reset".equalsIgnoreCase(s) || "default".equalsIgnoreCase(s)) {
            return InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_R);
        }
        if (s.length() == 1) {
            char c = s.charAt(0);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c - 'A' + 'a');
            }
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                return InputConstants.getKey("key.keyboard." + c);
            }
        }
        if (s.startsWith("mouse.")) {
            s = "key." + s;
        }
        if (!s.startsWith("key.")) {
            s = "key.keyboard." + s.toLowerCase();
        }
        return InputConstants.getKey(s);
    }

    private static void applyClientDoubleJump(net.minecraft.client.player.LocalPlayer player) {
        double yVel = 0.42D;
        MobEffectInstance jumpBoost = player.getEffect(MobEffects.JUMP);
        if (jumpBoost != null) {
            yVel += (double) ((jumpBoost.getAmplifier() + 1) * 0.1F);
        }
        Vec3 motion = player.getDeltaMovement();
        double newY = motion.y >= (yVel - 1.0E-3D) ? Math.min(motion.y + 0.1D, 1.0D) : yVel;
        player.setDeltaMovement(motion.x, newY, motion.z);
        player.hasImpulse = true;
        player.fallDistance = 0.0F;
    }
}
