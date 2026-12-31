package com.hollowmanor;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * The Long Man: 112 pixels (7 blocks) from foot to crown. Every pose is built from three things: how folded he is
 * (worked out from his real height), a blend of per-state poses, and a little inverse kinematics so that his feet and
 * hands always land on the ground when he walks or crawls.
 */
public class LongManModel extends EntityModel<LongMan> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(HollowManor.MODID, "long_man"), "main");

    // pixel sizes (kept in step with the texture)
    static final float THIGH = 24, SHIN = 22, FOOT = 2, UPPER = 30, FORE = 34, HAND = 6, CLAW = 9, TORSO = 36, NECK = 12, HEAD = 16;
    static final float HIP_Y = THIGH + SHIN + FOOT;   // 48

    private final ModelPart root, hips, torso, neck, head, jaw, hairBack, hairL, hairR, hairCap, skirt, skirtLow;
    private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], hand = new ModelPart[2];
    private final ModelPart[][] claws = new ModelPart[2][4];
    private final ModelPart[][] tips = new ModelPart[2][4];
    private final ModelPart[] thigh = new ModelPart[2], shin = new ModelPart[2], foot = new ModelPart[2];

    public LongManModel(ModelPart r) {
        root = r;
        hips = r.getChild("hips");
        torso = hips.getChild("torso");
        neck = torso.getChild("neck");
        head = neck.getChild("head");
        jaw = head.getChild("jaw");
        hairBack = head.getChild("hairBack");
        hairL = head.getChild("hairL");
        hairR = head.getChild("hairR");
        hairCap = head.getChild("hairCap");
        skirt = hips.getChild("skirt");
        skirtLow = skirt.getChild("low");
        for (int s = 0; s < 2; s++) {
            String n = s == 0 ? "L" : "R";
            arm[s] = torso.getChild("arm" + n);
            fore[s] = arm[s].getChild("fore");
            hand[s] = fore[s].getChild("hand");
            for (int c = 0; c < 4; c++) {
                claws[s][c] = hand[s].getChild("claw" + c);
                tips[s][c] = claws[s][c].getChild("tip");
            }
            thigh[s] = hips.getChild("leg" + n);
            shin[s] = thigh[s].getChild("shin");
            foot[s] = shin[s].getChild("foot");
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create(), PartPose.offset(0, 24 - HIP_Y, 0));
        PartDefinition torso = hips.addOrReplaceChild("torso",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4, -36, -2.5F, 8, 36, 5), PartPose.ZERO);
        PartDefinition skirt = hips.addOrReplaceChild("skirt",
                CubeListBuilder.create().texOffs(0, 76).addBox(-4, -2, -3, 8, 14, 6), PartPose.ZERO);
        skirt.addOrReplaceChild("low",
                CubeListBuilder.create().texOffs(30, 76).addBox(-5.5F, 12, -4, 11, 22, 8), PartPose.offset(0, -0.01F, 0));
        PartDefinition neck = torso.addOrReplaceChild("neck",
                CubeListBuilder.create().texOffs(64, 0).addBox(-1.5F, -12, -1.5F, 3, 12, 3), PartPose.offset(0, -36, 0));
        PartDefinition head = neck.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(32, 0).addBox(-3.5F, -16, -3.5F, 7, 10, 7), PartPose.offset(0, -12, 0));
        head.addOrReplaceChild("jaw",
                CubeListBuilder.create().texOffs(32, 18).addBox(-2.5F, 0, -2.5F, 5, 6, 5), PartPose.offset(0, -6, 0));
        head.addOrReplaceChild("hairCap",
                CubeListBuilder.create().texOffs(0, 108).addBox(-4, -17.3F, -4, 8, 3, 8), PartPose.ZERO);
        head.addOrReplaceChild("hairBack",
                CubeListBuilder.create().texOffs(104, 44).addBox(-4.5F, 0, 0, 9, 74, 1), PartPose.offset(0, -15, 3.1F));
        head.addOrReplaceChild("hairL",
                CubeListBuilder.create().texOffs(86, 44).addBox(-0.5F, 0, -3, 1, 70, 7), PartPose.offset(4.3F, -13, 0.3F));
        head.addOrReplaceChild("hairR",
                CubeListBuilder.create().texOffs(86, 44).addBox(-0.5F, 0, -3, 1, 70, 7), PartPose.offset(-4.3F, -13, 0.3F));
        for (int s = 0; s < 2; s++) {
            String n = s == 0 ? "L" : "R";
            float x = s == 0 ? 5.5F : -5.5F;
            PartDefinition a = torso.addOrReplaceChild("arm" + n,
                    CubeListBuilder.create().texOffs(84, 0).addBox(-1, 0, -1, 2, 30, 2), PartPose.offset(x, -34, 0));
            PartDefinition f = a.addOrReplaceChild("fore",
                    CubeListBuilder.create().texOffs(100, 0).addBox(-1, 0, -1, 2, 34, 2), PartPose.offset(0, 30, 0));
            PartDefinition h = f.addOrReplaceChild("hand",
                    CubeListBuilder.create().texOffs(110, 0).addBox(-1.5F, 0, -1.5F, 3, 6, 3), PartPose.offset(0, 34, 0));
            for (int c = 0; c < 4; c++) {
                PartDefinition cl = h.addOrReplaceChild("claw" + c, CubeListBuilder.create().texOffs(110, 12).addBox(-0.5F, 0, -0.5F, 1, 7, 1),
                        PartPose.offset(-1.05F + c * 0.7F, 6, c % 2 == 0 ? -0.8F : 0.6F));
                cl.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(118, 12).addBox(-0.5F, 0, -0.5F, 1, 6, 1),
                        PartPose.offset(0, 7, 0));
            }
            float lx = s == 0 ? 2.5F : -2.5F;
            PartDefinition t = hips.addOrReplaceChild("leg" + n,
                    CubeListBuilder.create().texOffs(0, 44).addBox(-1.5F, 0, -1.5F, 3, 24, 3), PartPose.offset(lx, 0, 0));
            PartDefinition sh = t.addOrReplaceChild("shin",
                    CubeListBuilder.create().texOffs(20, 44).addBox(-1, 0, -1, 2, 22, 2), PartPose.offset(0, 24, 0));
            sh.addOrReplaceChild("foot",
                    CubeListBuilder.create().texOffs(34, 44).addBox(-1.5F, 0, -5, 3, 2, 8), PartPose.offset(0, 22, 0));
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    // ------------------------------------------------------------------ poses
    // parameters: 0 armL pitch, 1 armL out, 2 armL elbow, 3 armR pitch, 4 armR out, 5 armR elbow,
    //             6 head pitch, 7 head roll, 8 head yaw, 9 sit, 10 claw spread, 11 sway, 12 walk, 13 hunch
    private static final int NP = 14;
    private static final float[][] BASE = new float[LongMan.STATES][NP];

    private static void pose(int state, float... v) {
        System.arraycopy(v, 0, BASE[state], 0, Math.min(v.length, NP));
    }

    static {
        pose(LongMan.IDLE, 0, .06F, 0, 0, .06F, 0, .1F, 0, 0, 0, .5F, 1, 0, 0);
        pose(LongMan.WATCH, 0, .1F, -.05F, 0, .1F, -.05F, .12F, .24F, 0, 0, .7F, 1, 0, 0);
        pose(LongMan.STALK, 0, .1F, -.05F, 0, .1F, -.05F, .12F, .24F, 0, 0, .7F, 1, 1, 0);
        pose(LongMan.APPROACH, 0, .08F, -.05F, 0, .08F, -.05F, .35F, 0, 0, 0, .5F, .6F, 1, 0.05F);
        pose(LongMan.KNOCK, -.15F, .1F, -.1F, -1.5F, .05F, -.45F, .55F, 0, 0, 0, .6F, .3F, 0, .15F);
        pose(LongMan.GRAB, -1.55F, .35F, -.15F, -1.55F, .35F, -.15F, .2F, 0, 0, 0, 1, 0, 0, .1F);
        pose(LongMan.DRAG, .9F, .1F, -.3F, .9F, .1F, -.3F, -.1F, 0, 0, 0, .9F, 0, .8F, .15F);
        pose(LongMan.CRY, -1.05F, .15F, -2.3F, -1.05F, .15F, -2.3F, .85F, 0, 0, 1, .2F, 0, 0, .35F);
        pose(LongMan.RISE, -.8F, .2F, -1.6F, -.8F, .2F, -1.6F, .5F, 0, 0, 0, .4F, 0, 0, .3F);
        pose(LongMan.CHASE, 0, .3F, -.5F, 0, .3F, -.5F, .25F, 0, 0, 0, 1, 0, 1.5F, .4F);
        pose(LongMan.SEARCH, 0, .1F, -.2F, 0, .1F, -.2F, .3F, 0, 0, 0, .5F, .4F, .6F, .3F);
        pose(LongMan.LEAVE, 0, .08F, 0, 0, .08F, 0, .1F, 0, 0, 0, .4F, .6F, 1, 0.05F);
        pose(LongMan.PEEK, -.6F, .1F, -.3F, -.6F, .1F, -.3F, .2F, 1.1F, 0, 0, .6F, 0, 0, .85F);
    }

    private static float bump(float x, float center, float half) {
        return Math.max(0.0F, 1.0F - Math.abs(x - center) / half);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(LongMan e, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        float partial = Mth.clamp(ageInTicks - e.tickCount, 0.0F, 1.0F);
        float h = Mth.lerp(partial, e.heightPrev, e.heightCur);
        float b = Mth.clamp((LongMan.FULL - h) / (LongMan.FULL - LongMan.MIN), 0.0F, 1.0F);

        // blend the per-state poses
        float[] P = new float[NP];
        float total = 0.0F;
        for (int s = 0; s < LongMan.STATES; s++) {
            float w = e.weights[s];
            if (w <= 0.001F) {
                continue;
            }
            total += w;
            for (int i = 0; i < NP; i++) {
                P[i] += BASE[s][i] * w;
            }
        }
        if (total > 0.0001F) {
            for (int i = 0; i < NP; i++) {
                P[i] /= total;
            }
        }
        float t = ageInTicks;
        float wKnock = e.weights[LongMan.KNOCK];
        float wCry = e.weights[LongMan.CRY] + e.weights[LongMan.RISE] * 0.4F;
        float wChase = e.weights[LongMan.CHASE];
        float wSearch = e.weights[LongMan.SEARCH];
        float wPeek = e.weights[LongMan.PEEK];

        // sitting is eased out while he gets up
        float sit = P[9];
        if (e.state() == LongMan.RISE) {
            sit = Math.max(sit, 1.0F - ease((e.clientAge + partial) / 150.0F));
        }
        sit = Mth.clamp(sit, 0.0F, 1.0F);

        float walkAmp = P[12];
        float amt = Math.min(1.0F, limbSwingAmount * 1.6F) * walkAmp;
        float phase = limbSwing * 0.42F;

        // ---- body fold
        float hipsY = Mth.lerp(ease(b), HIP_Y, 13.0F);
        hipsY = Mth.lerp(sit, hipsY, 11.0F);
        hipsY += Math.abs(Mth.sin(phase)) * 2.0F * amt * (1.0F - b);
        float cap = h * 16.0F;
        float reachUp = TORSO + NECK + HEAD;
        float theta = (float) Math.acos(Mth.clamp((cap - hipsY) / reachUp, 0.0F, 1.0F));
        theta = Mth.clamp(theta + P[13], 0.0F, 1.5F);
        theta = Mth.lerp(sit, theta, 0.5F + P[13] * 0.4F);
        // a tremble while he cries, a slow breath otherwise
        theta += Mth.sin(t * 0.9F) * 0.025F * wCry + Mth.sin(t * 0.07F) * 0.012F * P[11];

        hips.y = 24.0F - hipsY;
        hips.xRot = 0;
        torso.xRot = theta;
        torso.zRot = Mth.sin(phase) * 0.03F * amt;
        torso.yRot = Mth.cos(phase) * 0.08F * amt;

        // ---- head
        neck.xRot = -theta * 0.45F;
        float lookYaw = Mth.clamp(netHeadYaw, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
        float lookPitch = Mth.clamp(headPitch, -45.0F, 45.0F) * Mth.DEG_TO_RAD;
        head.xRot = -theta * 0.5F + lookPitch * 0.8F + P[6];
        head.yRot = lookYaw + P[8] + Mth.sin(t * 0.05F) * 0.9F * wSearch;
        head.zRot = P[7] + Mth.sin(t * 0.03F) * 0.04F * P[11];
        head.xRot -= Mth.sin(t * 0.9F) * 0.03F * wCry;
        {
            float hunt = Math.min(1.0F, e.weights[LongMan.CHASE] + e.weights[LongMan.STALK] * 0.6F + e.weights[LongMan.WATCH] * 0.4F);
            float r1 = Mth.sin(Mth.floor(t / 3.0F) * 12.9898F) * 43758.5453F;
            r1 -= Mth.floor(r1);
            float r2 = Mth.sin(Mth.floor(t / 5.0F) * 78.233F) * 24634.6345F;
            r2 -= Mth.floor(r2);
            if (r1 > 0.8F) {
                head.zRot += (r1 - 0.9F) * 3.2F * hunt;
                head.yRot += (r2 - 0.5F) * 0.9F * hunt;
            }
            head.xRot += (r2 > 0.9F ? 0.25F : 0.0F) * hunt;
        }
        // the hair always hangs straight down whatever he is doing, and stirs as if in a draught
        float comp = -(torso.xRot + neck.xRot + head.xRot);
        float stir = Mth.sin(t * 0.045F) * 0.05F + limbSwingAmount * 0.25F;
        float stir2 = Mth.sin(t * 0.06F + 1.7F) * 0.05F;
        hairBack.xRot = comp + 0.04F + stir;
        hairBack.yRot = -head.yRot;
        hairBack.zRot = Mth.sin(t * 0.03F) * 0.03F;
        hairL.xRot = comp + 0.02F + stir2;
        hairL.yRot = -head.yRot;
        hairL.zRot = 0.05F + Mth.sin(t * 0.05F) * 0.03F;
        hairR.xRot = comp + 0.02F - stir2;
        hairR.yRot = -head.yRot;
        hairR.zRot = -0.05F - Mth.sin(t * 0.05F + 1.0F) * 0.03F;
        skirt.xRot = Mth.sin(t * 0.05F) * 0.02F + limbSwingAmount * 0.08F;
        skirtLow.xRot = Mth.sin(t * 0.07F + 0.6F) * 0.03F;
        head.yRot += Mth.sin(t * 0.045F + 1.0F) * 0.5F * wPeek;

        // ---- jaw: it drops away from the skull; wide when he cries, hunts or grabs
        float open = 0.1F + 0.04F * Mth.sin(t * 0.04F)
                + 0.55F * wCry * (0.5F + 0.5F * Mth.sin(t * 0.9F))
                + 0.95F * wChase + 0.8F * e.weights[LongMan.GRAB] + 0.3F * e.weights[LongMan.RISE]
                + 0.25F * e.weights[LongMan.WATCH] + 0.35F * wPeek + 0.4F * e.weights[LongMan.SEARCH];
        open = Mth.clamp(open, 0.0F, 1.0F);
        jaw.y = -6.0F + 5.0F * open;
        jaw.xRot = 0.2F * open;

        // ---- legs: two-bone IK to feet that swing and lift while he walks
        float stride = 13.0F * amt;
        for (int s = 0; s < 2; s++) {
            float ph = phase + (s == 0 ? 0.0F : (float) Math.PI);
            float zt = Mth.sin(ph) * stride - 10.0F * ease(b);
            float lift = Math.max(0.0F, Mth.cos(ph)) * (7.0F * amt) * (1.0F - 0.5F * b);
            float[] ik = solve(THIGH, SHIN, hipsY, zt, FOOT + lift, true);
            float thighX = ik[0];
            float shinX = ik[1];
            // sitting: thigh forward, shin down
            thighX = Mth.lerp(sit, thighX, -1.5F);
            shinX = Mth.lerp(sit, shinX, 1.55F);
            thigh[s].xRot = thighX;
            shin[s].xRot = shinX;
            foot[s].xRot = -(thighX + shinX) + (sit > 0.5F ? 0.0F : 0.0F);
            thigh[s].zRot = (s == 0 ? -1.0F : 1.0F) * (0.05F + 0.1F * sit);
        }

        // ---- arms
        float shoulderZ = 34.0F * Mth.sin(theta);
        float shoulderY = hipsY + 34.0F * Mth.cos(theta);
        float ikBlend = ease((b - 0.45F) / 0.4F) * (1.0F - sit);
        for (int s = 0; s < 2; s++) {
            float pitch = s == 0 ? P[0] : P[3];
            float out = s == 0 ? P[1] : P[4];
            float elbow = s == 0 ? P[2] : P[5];
            float ph = phase + (s == 0 ? (float) Math.PI : 0.0F);
            // natural swing and sway
            pitch += Mth.cos(ph) * 0.4F * amt * (1.0F - b);
            pitch += Mth.sin(t * 0.06F + s * 1.7F) * 0.04F * P[11];
            out += Mth.sin(t * 0.05F + s) * 0.03F * P[11];
            // chase: the arms flail
            pitch += Mth.cos(ph * 1.0F) * 0.9F * wChase;
            if (s == 1) {
                // knocking: the right fist falls onto the door
                float k = (e.clientAge + partial) % 90.0F;
                float strike = bump(k, 12, 4) + bump(k, 22, 4) + bump(k, 32, 4);
                pitch += strike * 0.28F * wKnock;
                elbow -= strike * 0.8F * wKnock;
                pitch -= (1.0F - Math.min(1.0F, strike)) * 0.12F * wKnock;
            }
            // hands at the face, shaking, while crying
            pitch += Mth.sin(t * 0.9F + s) * 0.05F * wCry;
            float relPose = pitch - theta * (1.0F - 0.75F * sit) * (1.0F - ikBlend) * (e.state() == LongMan.CRY ? 0.3F : 1.0F);

            float armX = relPose;
            float foreX = elbow;
            if (ikBlend > 0.01F) {
                float reach = 16.0F + Mth.sin(ph + (float) Math.PI) * 12.0F * amt;
                float lifted = Math.max(0.0F, Mth.cos(ph)) * 8.0F * amt;
                float[] ik = solve(UPPER, FORE + HAND, shoulderY, reach, 3.0F + lifted, false);
                // ik angles are absolute; the arm hangs from the torso, which is already turned by theta
                float ikArm = ik[0] - theta;
                armX = Mth.lerp(ikBlend, armX, ikArm);
                foreX = Mth.lerp(ikBlend, foreX, ik[1]);
            }
            arm[s].xRot = armX;
            arm[s].zRot = (s == 0 ? -1.0F : 1.0F) * out;
            fore[s].xRot = foreX;
            hand[s].xRot = -foreX * 0.25F + 0.2F;
            float spread = P[10];
            for (int c = 0; c < 4; c++) {
                float tw = Mth.sin(t * 0.11F + c * 1.3F + s) * 0.08F;
                claws[s][c].zRot = (c - 1.5F) * 0.22F * spread + tw * 0.5F;
                claws[s][c].xRot = -0.25F - spread * 0.25F + tw + (e.state() == LongMan.GRAB ? -0.2F : 0.0F);
                tips[s][c].xRot = 0.55F + 0.35F * spread + Mth.sin(t * 0.13F + c * 1.9F + s) * 0.18F + (e.state() == LongMan.GRAB ? 0.5F : 0.0F);
            }
        }
    }

    /**
     * Two-bone inverse kinematics in the side view (y up, z forward). The root joint is at height rootY, the target
     * is zt ahead and yt above the ground. Returns xRot angles for the first bone (absolute) and the second (relative).
     * kneeForward: legs bend with the knee in front; arms with the elbow behind.
     */
    private static float[] solve(float l1, float l2, float rootY, float zt, float yt, boolean kneeForward) {
        float dy = rootY - yt;
        float d = (float) Math.sqrt(zt * zt + dy * dy);
        d = Mth.clamp(d, 0.5F, l1 + l2 - 0.05F);
        float alpha = (float) Math.atan2(zt, Math.max(dy, 0.01F));                         // line to the target, forward of vertical
        float beta = (float) Math.acos(Mth.clamp((l1 * l1 + d * d - l2 * l2) / (2.0F * l1 * d), -1.0F, 1.0F));
        float kappa = (float) Math.acos(Mth.clamp((l1 * l1 + l2 * l2 - d * d) / (2.0F * l1 * l2), -1.0F, 1.0F));
        float flex = (float) Math.PI - kappa;
        // knee (and, for crawling, elbow) points up and forward; the lower bone folds back
        return new float[] {-(alpha + beta), flex};
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        root.render(poseStack, buffer, light, overlay, r, g, b, a);
    }
}
