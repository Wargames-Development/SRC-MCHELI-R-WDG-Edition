package mcheli.aircraft;

import mcheli.MCH_BaseInfo;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.MCH_MOD;
import mcheli.MCH_ThermalProfiles;
import mcheli.hud.VehicleHudProfile;
import mcheli.weapon.MCH_WeaponInfoManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.model.IModelCustom;

import java.util.*;

public abstract class MCH_AircraftInfo extends MCH_BaseInfo {

    public static Map<String, MCH_AircraftInfo> allAircraftInfo = new HashMap<>();

    public final String name;
    public String displayName;
    public HashMap displayNameLang;
    public int itemID;
    public List recipeString;
    public List recipe;
    public boolean isShapedRecipe;
    public String category;
    public boolean isEnableGunnerMode;
    public int cameraZoom;
    private final MCH_ThermalProfiles thermalProfiles = new MCH_ThermalProfiles();
    public boolean isEnableConcurrentGunnerMode;
    /** Whether an AI gunner mounted as pilot may drive/fly this aircraft. */
    public boolean canGunnerMoveVehicle;
    public boolean isEnableNightVision;
    public boolean isEnableEntityRadar;
    public boolean isEnableEjectionSeat;
    public boolean isEnableParachuting;
    public MCH_AircraftInfo.Flare flare;
    public MCH_AircraftInfo.Chaff chaff;
    public MCH_AircraftInfo.Maintenance maintenance;
    public MCH_AircraftInfo.APS aps;
    public MCH_AircraftInfo.ECMJammer ecmJammer;
    public float bodyHeight;
    public float bodyWidth;
    public boolean isFloat;
    public float floatOffset;
    public float gravity;
    public float gravityInWater;
    public int maxHp;
    // Unset pickup options inherit the server config.
    private Boolean survivalPickup;
    private Boolean breakableOnlyPickaxe;
    public float armorMinDamage;
    public float armorMaxDamage;
    public float armorDamageFactor;
    public boolean enableBack;
    public int inventorySize;
    public boolean isUAV;
    public boolean isSmallUAV;
    public boolean isTargetDrone;
    public float autoPilotRot;
    public float onGroundPitch;
    public boolean canMoveOnGround;
    public boolean canRotOnGround;
    public List weaponSetList;
    private String weaponBarOrder;
    private int[] weaponBarIds;
    public List seatList;
    public List exclusionSeatList;
    public VehicleHudProfile hudProfile;
    public float damageFactor;
    public float submergedDamageHeight;
    public boolean regeneration;
    public List extraBoundingBox;
    public List wheels;
    public int maxFuel;
    public float fuelConsumption;
    public float fuelSupplyRange;
    public float ammoSupplyRange;
    public float repairOtherVehiclesRange;
    public int repairOtherVehiclesValue;
    public float stealth;
    public boolean canRide;
    public float entityWidth;
    public float entityHeight;
    public float entityPitch;
    public float entityRoll;
    public float stepHeight;
    public List entityRackList;
    public int mobSeatNum;
    public int entityRackNum;
    public MCH_MobDropOption mobDropOption;
    public List repellingHooks;
    public List rideRacks;
    public List particleSplashs;
    public List searchLights;
    public float rotorSpeed;
    public boolean enableSeaSurfaceParticle;
    public float pivotTurnThrottle;
    public float trackRollerRot;
    public float partWheelRot;
    public float onGroundPitchFactor;
    public float onGroundRollFactor;
    public Vec3 turretPosition;
    public boolean defaultFreelook;
    public Vec3 unmountPosition;
    public float thirdPersonDist;
    public float markerWidth;
    public float markerHeight;
    public float bbZmin;
    public float bbZmax;
    public float bbZ;
    public boolean alwaysCameraView;
    public List<CameraPosition> cameraPosition;
    public float cameraRotationSpeed;
    public static final float DEFAULT_TURRET_ROTATION_SPEED = 60.0F;
    public float turretRotationSpeed = DEFAULT_TURRET_ROTATION_SPEED;
    public float speed;
    public float motionFactor;
    public float mobilityYaw;
    public float mobilityPitch;
    public float mobilityRoll;
    public float mobilityYawOnGround;
    public float minRotationPitch;
    public float maxRotationPitch;
    public float minRotationRoll;
    public float maxRotationRoll;
    public boolean limitRotation;
    public float throttleUpDown;
    public float throttleUpDownOnEntity;
    public int textureCount;
    public float particlesScale;
    public boolean hideEntity;
    public boolean smoothShading;
    public String soundMove;
    public float soundRange;
    public float soundVolume;
    public float soundPitch;
    public int destroyRewardSLMin;
    public int destroyRewardSLMax;
    public int destroyRewardGEMin;
    public int destroyRewardGEMax;
    public int destroyRewardRPMin;
    public int destroyRewardRPMax;
    public IModelCustom model;
    public List hatchList;
    public List cameraList;
    public List partWeapon;
    public List partWeaponBay;
    public List partTurretWeaponBay;
    public List canopyList;
    public List landingGear;
    public List partThrottle;
    public List partRotPart;
    public List partTurretRotPart;
    public List partCrawlerTrack;
    public List partTrackRoller;
    public List partWheel;
    public List partSteeringWheel;
    public List lightHatchList;
    /**
     * 雷达种类
     */
    public EnumRadarType radarType = EnumRadarType.EARLY_AA;
    /**
     * RWR种类
     */
    public EnumRWRType rwrType = EnumRWRType.DIGITAL;
    /**
     * 是否启用新雷达扫描动画面板
     */
    public boolean enableRadar = false;
    /** Enables the legacy artillery radar independently of the search-radar panel. */
    public boolean hasMortarRadar = false;
    public double mortarRadarMaxDist = -1.0D;
    /**
     * 水平扫描扇区总角度
     */
    public float radarScanAzimuthDeg = 120.0F;
    /**
     * 雷达面板填充透明度(0~1)
     */
    public float radarPanelFillAlpha = 0.30F;
    /**
     * 是否让雷达水平主方向跟随坦克炮塔偏航（仅坦克生效）
     */
    public boolean radarFollowTurretYaw = false;
    /**
     * 俯仰扫描扇区总角度(0~180)
     */
    public float radarScanElevationDeg = 40.0F;
    /**
     * 雷达扫描周期(tick)
     */
    public int radarScanTick = 12;
    /**
     * 扫描命中基础概率(0~1)
     */
    public float radarDetectChanceBase = 0.75F;
    /**
     * 距离增益近端系数（0米）
     */
    public float radarGainNearFactor = 1.5F;
    /**
     * 距离增益远端系数（最大探测距离）
     */
    public float radarGainFarFactor = 0.5F;
    /**
     * 载具RCS前向系数（0.01~10）
     */
    public float radarRcsFrontFactor = 1.0F;
    /**
     * 载具RCS侧向系数（0.01~10）
     */
    public float radarRcsSideFactor = 1.0F;
    /**
     * 载具RCS后向系数（0.01~10）
     */
    public float radarRcsRearFactor = 1.0F;
    /**
     * 载具RCS接触保持时间系数（0.01~10）
     */
    public float radarRcsTimeFactor = 1.0F;
    // Scales incoming detection distance after aspect interpolation, independent of radar gain.
    public float radarDetectionRangeFactor = 1.0F;
    /**
     * 目标接触显示保持时长(tick)
     */
    public int radarContactHoldTick = 40;
    /**
     * 俯仰扫描参考系：HORIZON | AIRCRAFT
     */
    public String radarElevationReference = "HORIZON";
    /**
     * 俯仰扫描覆盖模式：UP_ONLY | FULL
     */
    public String radarElevationCoverage = "UP_ONLY";
    /**
     * 是否允许该载机启用BVR索敌/火控显示
     */
    public boolean enableBVR = false;
    /**
     * 该载机雷达最大索敌显示距离(米)，超过该距离不显示目标
     */
    public float radarMaxTargetRange = 3000.0F;
    /**
     * 雷达最小扫描高度(AGL)，低于该高度不参与扫描（SRC/TWS）
     */
    public float radarMinScanAltitude = 10.0F;
    /**
     * 雷达最大扫描高度(AGL)，高于该高度不参与扫描（GMTI模式）
     */
    public float radarMaxScanAltitude = 25.0F;
    /**
     * 雷达搜索模式：SRC | TWS | GMTI_SRC | GMTI_TWS | MULTI_SRC | MULTI_TWS
     */
    public String radarSearchType = "SRC";
    /**
     * 雷达跟踪最大水平角度
     */
    public float radarTrackAzimuthDeg = 90.0F;
    /**
     * 雷达跟踪最大俯仰角度
     */
    public float radarTrackElevationDeg = 45.0F;
    /**
     * 手动切换放弃目标后，禁止重选冷却tick
     */
    public int radarRetargetCooldownTick = 40;
    /**
     * 当前载具在现代对空雷达中显示的名字
     */
    public String nameOnModernAARadar = "";
    /**
     * 当前载具在高级对空雷达中显示的名字
     */
    public String nameOnAdvancedAARadar = "";
    /**
     * 当前载具在早期对空雷达中显示的名字
     */
    public String nameOnEarlyAARadar = "";
    /**
     * 当前载具在现代对地雷达中显示的名字
     */
    public String nameOnModernASRadar = "";
    /**
     * 当前载具在早期对地雷达中显示的名字
     */
    public String nameOnEarlyASRadar = "";

    /**
     * Radar range limits (blocks). If 0, this mod behaves like it does today (no extra range restriction).
     * AirRadarRange is used when my RadarType is AA.
     * GroundRadarRange is used when my RadarType is AS.
     */
    public float airRadarRange = 0.0F;
    public float groundRadarRange = 0.0F;

    /**
     * Visibility multiplier applied when this vehicle is the TARGET.
     * 1.0 = normal, < 1 = stealthier (detected closer), > 1 = louder (detected farther)
     */
    public float stealthFactor = 1.0F;
    /**
     * 载具在RWR上的名称
     */
    public String nameOnRWR = "?";
    /**
     * 载具被摧毁时爆炸范围
     */
    public float explosionSizeByCrash = 5;
    /**
     * 倒车速度倍率，默认1
     */
    public float throttleDownFactor = 1;
    /**
     * 箔条生效时长
     */
    public int chaffUseTime = 100;
    /**
     * 箔条冷却时长
     */
    public int chaffWaitTime = 400;
    public int flareCapacity = 30;
    public int chaffCapacity = 30;
    public int flareReleaseCooldown = 10;
    public int chaffReleaseCooldown = 10;
    /**
     * 维修系统生效时长 （时长即为回血百分比）
     */
    public int maintenanceUseTime = 20;
    /**
     * 维修系统冷却时长
     */
    public int maintenanceWaitTime = 300;
    /**
     * 载具瘫痪阈值，血量低于此百分比将关闭载具引擎
     */
    public int engineShutdownThreshold = 20;
    /**
     * APS生效时长
     */
    public int apsUseTime = 100;
    /**
     * APS冷却时长
     */
    public int apsWaitTime = 400;
    /**
     * APS范围
     */
    public int apsRange = 8;
    /** Interceptor charges for a tank APS. */
    public int apsShots = 4;
    /**
     * 电子干扰类型，0为机载电子干扰，1为机载电子攻击
     */
    public int ecmJammerType = 0;
    /**
     * 电子干扰生效时长
     */
    public int ecmJammerUseTime = 100;
    /**
     * 电子干扰冷却时长
     */
    public int ecmJammerWaitTime = 400;
    /** Horizontal (X/Z) radius in blocks affected by this ECM jammer. */
    public float ecmJammerRange = 80.0F;
    /**
     * 是否有RWR
     */
    /**
     * 是否有RWR
     */
    public boolean hasRWR = false;

    /**
     * 是否属于可被反辐射导弹（HARM）攻击的地面防空雷达目标
     */
    public boolean hasAARadar = false;
    /**
     * hud自定义字段，用于指示载具hud
     */
    public int hudType = 0;
    /**
     * hud自定义字段，用于指示载具weaponGroupType
     */
    public int weaponGroupType = 0;
    /**
     * 载具爆炸倍率，最终的爆炸伤害=爆炸伤害*爆炸倍率
     */
    public float armorExplosionDamageMultiplier = 1.0f;
    public float armorMinExplosionDamage;
    public List<Float> impactAngleThresholds;
    public List<Float> impactAngleCoefficients;
    public float impactRicochetStartAngle;
    public List<SignMarker> signMarkers;

    /**
     * 是否有光电干扰机，永远不会被激光弹锁定
     */
    public boolean hasPhotoelectricJammer = false;
    public boolean hasDIRCM = false;

    private List textureNameList;
    private String lastWeaponType = "";
    private int lastWeaponIndex = -1;
    private MCH_AircraftInfo.PartWeapon lastWeaponPart;

    public MCH_AircraftInfo(String s) {
        this.name = s;
        this.displayName = this.name;
        this.displayNameLang = new HashMap();
        this.itemID = 0;
        this.recipeString = new ArrayList();
        this.recipe = new ArrayList();
        this.isShapedRecipe = true;
        this.category = "zzz";
        this.isEnableGunnerMode = false;
        this.isEnableConcurrentGunnerMode = false;
        this.canGunnerMoveVehicle = true;
        this.isEnableNightVision = false;
        this.isEnableEntityRadar = false;
        this.hasAARadar = false;
        this.enableRadar = false;
        this.hasMortarRadar = false;
        this.mortarRadarMaxDist = -1.0D;
        this.radarScanAzimuthDeg = 120.0F;
        this.radarPanelFillAlpha = 0.30F;
        this.radarFollowTurretYaw = false;
        this.radarScanElevationDeg = 40.0F;
        this.radarScanTick = 12;
        this.radarDetectChanceBase = 0.75F;
        this.radarGainNearFactor = 1.5F;
        this.radarGainFarFactor = 0.5F;
        this.radarRcsFrontFactor = 1.0F;
        this.radarRcsSideFactor = 1.0F;
        this.radarRcsRearFactor = 1.0F;
        this.radarRcsTimeFactor = 1.0F;
        this.radarContactHoldTick = 40;
        this.radarElevationReference = "HORIZON";
        this.radarElevationCoverage = "UP_ONLY";
        this.enableBVR = false;
        this.radarMaxTargetRange = 3000.0F;
        this.radarMinScanAltitude = 10.0F;
        this.radarMaxScanAltitude = 25.0F;
        this.radarSearchType = "SRC";
        this.radarTrackAzimuthDeg = 90.0F;
        this.radarTrackElevationDeg = 45.0F;
        this.radarRetargetCooldownTick = 40;
        this.nameOnRWR = "?";
        this.isEnableEjectionSeat = false;
        this.isEnableParachuting = false;
        this.flare = new MCH_AircraftInfo.Flare();
        this.weaponSetList = new ArrayList();
        this.seatList = new ArrayList();
        this.exclusionSeatList = new ArrayList();
        this.hudProfile = getDefaultHudProfile();
        this.bodyHeight = 0.7F;
        this.bodyWidth = 2.0F;
        this.isFloat = false;
        this.floatOffset = 0.0F;
        this.gravity = -0.04F;
        this.gravityInWater = -0.04F;
        this.maxHp = 50;
        this.damageFactor = 0.2F;
        this.submergedDamageHeight = 0.0F;
        this.inventorySize = 0;
        this.armorDamageFactor = 1.0F;
        this.armorMaxDamage = 100000.0F;
        this.armorMinDamage = 0.0F;
        this.enableBack = false;
        this.isUAV = false;
        this.isSmallUAV = false;
        this.isTargetDrone = false;
        this.autoPilotRot = -0.6F;
        this.regeneration = false;
        this.onGroundPitch = 0.0F;
        this.canMoveOnGround = true;
        this.canRotOnGround = true;
        this.cameraZoom = this.getDefaultMaxZoom();
        this.extraBoundingBox = new ArrayList();
        this.maxFuel = 0;
        this.fuelConsumption = 1.0F;
        this.fuelSupplyRange = 0.0F;
        this.ammoSupplyRange = 0.0F;
        this.repairOtherVehiclesRange = 0.0F;
        this.repairOtherVehiclesValue = 10;
        this.stealth = 0.0F;
        this.canRide = true;
        this.entityWidth = 1.0F;
        this.entityHeight = 1.0F;
        this.entityPitch = 0.0F;
        this.entityRoll = 0.0F;
        this.stepHeight = this.getDefaultStepHeight();
        this.entityRackList = new ArrayList();
        this.mobSeatNum = 0;
        this.entityRackNum = 0;
        this.mobDropOption = new MCH_MobDropOption();
        this.repellingHooks = new ArrayList();
        this.rideRacks = new ArrayList();
        this.particleSplashs = new ArrayList();
        this.searchLights = new ArrayList();
        this.markerHeight = 1.0F;
        this.markerWidth = 2.0F;
        this.bbZmax = 1.0F;
        this.bbZmin = -1.0F;
        this.rotorSpeed = this.getDefaultRotorSpeed();
        this.wheels = this.getDefaultWheelList();
        this.onGroundPitchFactor = 0.0F;
        this.onGroundRollFactor = 0.0F;
        this.turretPosition = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        this.defaultFreelook = false;
        this.unmountPosition = null;
        this.thirdPersonDist = 4.0F;
        this.cameraPosition = new ArrayList();
        this.alwaysCameraView = false;
        this.cameraRotationSpeed = 1000.0F;
        this.speed = 0.1F;
        this.motionFactor = 0.96F;
        this.mobilityYaw = 1.0F;
        this.mobilityPitch = 1.0F;
        this.mobilityRoll = 1.0F;
        this.mobilityYawOnGround = 1.0F;
        this.minRotationPitch = this.getMinRotationPitch();
        this.maxRotationPitch = this.getMaxRotationPitch();
        this.minRotationRoll = this.getMinRotationPitch();
        this.maxRotationRoll = this.getMaxRotationPitch();
        this.limitRotation = false;
        this.throttleUpDown = 1.0F;
        this.throttleUpDownOnEntity = 2.0F;
        this.pivotTurnThrottle = 0.0F;
        this.trackRollerRot = 30.0F;
        this.partWheelRot = 30.0F;
        this.textureNameList = new ArrayList();
        this.textureNameList.add(this.name);
        this.textureCount = 0;
        this.particlesScale = 1.0F;
        this.enableSeaSurfaceParticle = false;
        this.hideEntity = false;
        this.smoothShading = true;
        this.soundMove = "";
        this.soundPitch = 1.0F;
        this.soundVolume = 1.0F;
        this.soundRange = this.getDefaultSoundRange();
        this.destroyRewardSLMin = -1;
        this.destroyRewardSLMax = -1;
        this.destroyRewardGEMin = -1;
        this.destroyRewardGEMax = -1;
        this.destroyRewardRPMin = -1;
        this.destroyRewardRPMax = -1;
        this.model = null;
        this.hatchList = new ArrayList();
        this.cameraList = new ArrayList();
        this.partWeapon = new ArrayList();
        this.lastWeaponPart = null;
        this.partWeaponBay = new ArrayList();
        this.partTurretWeaponBay = new ArrayList();
        this.canopyList = new ArrayList();
        this.landingGear = new ArrayList();
        this.partThrottle = new ArrayList();
        this.partRotPart = new ArrayList();
        this.partTurretRotPart = new ArrayList();
        this.partCrawlerTrack = new ArrayList();
        this.partTrackRoller = new ArrayList();
        this.partWheel = new ArrayList();
        this.partSteeringWheel = new ArrayList();
        this.lightHatchList = new ArrayList();
        this.impactAngleThresholds = new ArrayList<Float>();
        this.impactAngleCoefficients = new ArrayList<Float>();
        this.impactRicochetStartAngle = 89.0F;
        this.signMarkers = new ArrayList<SignMarker>();
        setImpactAngleCoefficientDefault(false);
    }

    public void setImpactAngleCoefficientDefault(boolean tankType) {
        if (tankType) {
            setImpactAngleCoefficient("0,1,60,0.8,67,0.7,72,0.6,78,0.4,81,-1");
        } else {
            setImpactAngleCoefficient("0,1,89,-1");
        }
    }

    public void setImpactAngleCoefficient(String data) {
        this.impactAngleThresholds.clear();
        this.impactAngleCoefficients.clear();
        this.impactRicochetStartAngle = 181.0F;
        if (data == null || data.trim().isEmpty()) {
            return;
        }
        String[] s = data.split("\\s*,\\s*");
        for (int i = 0; i + 1 < s.length; i += 2) {
            float angle = this.toFloat(s[i], 0.0F, 180.0F);
            float coeff = this.toFloat(s[i + 1], -1.0F, 1000.0F);
            if (coeff < 0.0F) {
                this.impactRicochetStartAngle = angle;
                break;
            }
            this.impactAngleThresholds.add(Float.valueOf(angle));
            this.impactAngleCoefficients.add(Float.valueOf(coeff));
        }
        if (this.impactAngleThresholds.isEmpty()) {
            this.impactAngleThresholds.add(Float.valueOf(0.0F));
            this.impactAngleCoefficients.add(Float.valueOf(1.0F));
        } else if (this.impactAngleThresholds.get(0).floatValue() > 0.0F) {
            this.impactAngleThresholds.add(0, Float.valueOf(0.0F));
            this.impactAngleCoefficients.add(0, this.impactAngleCoefficients.get(0));
        }
    }

    public float applyExplosionArmor(float damage) {
        float scaled = damage * armorExplosionDamageMultiplier;
        // Blast damage bypasses direct-hit armor. Apply the optional deduction once per blast.
        return armorMinExplosionDamage > 0.0F ? Math.max(0.0F, scaled - armorMinExplosionDamage) : scaled;
    }

    public float getImpactAngleCoefficientValue(float angleDeg) {
        float absAngle = Math.abs(angleDeg);
        float coeff = this.impactAngleCoefficients.isEmpty() ? 1.0F : this.impactAngleCoefficients.get(0).floatValue();
        for (int i = 1; i < this.impactAngleThresholds.size() && i < this.impactAngleCoefficients.size(); i++) {
            if (absAngle >= this.impactAngleThresholds.get(i).floatValue()) {
                coeff = this.impactAngleCoefficients.get(i).floatValue();
            } else {
                break;
            }
        }
        return coeff;
    }

    public boolean isImpactRicochet(float angleDeg) {
        return Math.abs(angleDeg) >= this.impactRicochetStartAngle;
    }

    public static String[] getCannotReloadItem() {
        return new String[]{"DisplayName", "AddDisplayName", "ItemID", "AddRecipe", "AddShapelessRecipe", "InventorySize", "Sound", "UAV", "SmallUAV", "TargetDrone", "Category"};
    }

    public abstract Item getItem();

    public ItemStack getItemStack() {
        return new ItemStack(this.getItem());
    }

    public abstract String getDirectoryName();

    public abstract String getKindName();

    public float getDefaultSoundRange() {
        return 100.0F;
    }

    public List getDefaultWheelList() {
        return new ArrayList();
    }

    public float getDefaultRotorSpeed() {
        return 0.0F;
    }

    private float getDefaultStepHeight() {
        return 0.0F;
    }

    public boolean haveRepellingHook() {
        return this.repellingHooks.size() > 0;
    }

    public boolean haveFlare() {
        return this.flare.types.length > 0;
    }

    public boolean haveCanopy() {
        return this.canopyList.size() > 0;
    }

    public boolean haveLandingGear() {
        return this.landingGear.size() > 0;
    }

    private int parseRewardValueOrFallback(String value, int fallback, String keyName) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return Math.max(0, parsed);
        } catch (Exception e) {
            MCH_Lib.Log("[" + this.name + "] Invalid " + keyName + " value: " + value + ". fallback=" + fallback);
            return fallback;
        }
    }

    private int[] parseDestroyRewardRange(String data, int currentMin, int currentMax, String keyName) {
        String[] values = this.splitParam(data);
        if (values.length < 2) {
            MCH_Lib.Log("[" + this.name + "] Invalid " + keyName + " format: " + data + ". expected min,max");
            return new int[]{currentMin, currentMax};
        }
        int min = parseRewardValueOrFallback(values[0], currentMin, keyName + ".min");
        int max = parseRewardValueOrFallback(values[1], currentMax, keyName + ".max");
        if (min >= 0 && max >= 0 && min > max) {
            int t = min;
            min = max;
            max = t;
        }
        return new int[]{min, max};
    }

    private int parseDestroyRewardSingle(String data, int currentValue, String keyName) {
        return parseRewardValueOrFallback(data, currentValue, keyName);
    }

    private void normalizeDestroyRewardRanges() {
        if (this.destroyRewardSLMin >= 0 && this.destroyRewardSLMax >= 0 && this.destroyRewardSLMin > this.destroyRewardSLMax) {
            int t = this.destroyRewardSLMin;
            this.destroyRewardSLMin = this.destroyRewardSLMax;
            this.destroyRewardSLMax = t;
        }
        if (this.destroyRewardGEMin >= 0 && this.destroyRewardGEMax >= 0 && this.destroyRewardGEMin > this.destroyRewardGEMax) {
            int t = this.destroyRewardGEMin;
            this.destroyRewardGEMin = this.destroyRewardGEMax;
            this.destroyRewardGEMax = t;
        }
        if (this.destroyRewardRPMin >= 0 && this.destroyRewardRPMax >= 0 && this.destroyRewardRPMin > this.destroyRewardRPMax) {
            int t = this.destroyRewardRPMin;
            this.destroyRewardRPMin = this.destroyRewardRPMax;
            this.destroyRewardRPMax = t;
        }
    }

    private void applyApsRadarDefaults() {
        if (this.aps == null) return;

        // APS uses its own projectile-interception logic. Do not implicitly
        // expose the general-purpose radar/BVR HUD just because APS exists.
        // Vehicles with search radar must opt in with EnableRadar/EnableBVR.

        if (Math.abs(this.radarScanElevationDeg - 40.0F) < 0.01F) this.radarScanElevationDeg = 80.0F;
        if (!this.radarFollowTurretYaw) this.radarFollowTurretYaw = true;
        if (Math.abs(this.radarPanelFillAlpha - 0.30F) < 0.01F) this.radarPanelFillAlpha = 0.15F;
        if (Math.abs(this.radarScanAzimuthDeg - 120.0F) < 0.01F) this.radarScanAzimuthDeg = 360.0F;
        if (this.radarScanTick == 12) this.radarScanTick = 10;
        if (Math.abs(this.radarDetectChanceBase - 0.75F) < 0.01F) this.radarDetectChanceBase = 0.6F;
        if (this.radarContactHoldTick == 40) this.radarContactHoldTick = 80;
        if (Math.abs(this.radarMaxTargetRange - 3000.0F) < 0.01F) this.radarMaxTargetRange = 128.0F;
        if (Math.abs(this.radarTrackElevationDeg - 45.0F) < 0.01F) this.radarTrackElevationDeg = 75.0F;
        if (this.radarSearchType.equals("SRC")) this.radarSearchType = "TWS";
        if (this.radarMinScanAltitude == 10.0F) this.radarMinScanAltitude = 0.0F;
        if (this.radarMaxScanAltitude == 25.0F) this.radarMaxScanAltitude = 10.0F;
        if (this.nameOnRWR.equals("?")) this.nameOnRWR = "APS";
    }

    // Ammo arrays, firing packets and animated parts all use the original definition IDs.
    private void resolveWeaponBarOrder() {
        if (weaponBarOrder == null) return;
        int[] order = new int[getWeaponNum()];
        boolean[] used = new boolean[order.length];
        int index = 0;
        for (String weapon : weaponBarOrder.split(",", -1)) {
            int id = getWeaponIdByName(weapon.trim());
            if (id < 0 || used[id]) throw new IllegalArgumentException("Unknown or repeated WeaponBarOrder entry " + weapon);
            order[index++] = id;
            used[id] = true;
        }
        for (int id = 0; id < used.length; id++) if (!used[id]) order[index++] = id;
        weaponBarIds = order;
    }

    int weaponBarId(int position) {
        return weaponBarIds == null ? position : weaponBarIds[position];
    }

    int weaponBarPosition(int id) {
        if (weaponBarIds == null || id < 0) return id;
        for (int i = 0; i < weaponBarIds.length; i++) if (weaponBarIds[i] == id) return i;
        return -1;
    }

    public boolean isValidData() throws Exception {
        resolveWeaponBarOrder();
        normalizeDestroyRewardRanges();
        applyApsRadarDefaults();
        if (this.cameraPosition.size() <= 0) {
            this.cameraPosition.add(new MCH_AircraftInfo.CameraPosition());
        }

        this.bbZ = (this.bbZmax + this.bbZmin) / 2.0F;
        if (this.isTargetDrone) {
            this.isUAV = true;
        }

        if (this.isEnableParachuting && this.repellingHooks.size() > 0) {
            this.isEnableParachuting = false;
            this.repellingHooks.clear();
        }

        if (this.isUAV) {
            this.alwaysCameraView = true;
            if (this.seatList.size() == 0) {
                MCH_SeatInfo i = new MCH_SeatInfo(Vec3.createVectorHelper(0.0D, 0.0D, 0.0D), false);
                this.seatList.add(i);
            }
        }

        this.mobSeatNum = this.seatList.size();
        this.entityRackNum = this.entityRackList.size();
        if (this.getNumSeat() < 1) {
            throw new Exception();
        } else {
            int var10;
            Iterator var11 = this.entityRackList.iterator();

            while (var11.hasNext()) {
                MCH_SeatRackInfo wb = (MCH_SeatRackInfo) var11.next();
                this.seatList.add(wb);
            }

            this.entityRackList.clear();

            if (this.textureNameList.size() < 1) {
                throw new Exception();
            } else {
                if (this.itemID <= 0) {
                }

                for (var10 = 0; var10 < this.partWeaponBay.size(); ++var10) {
                    MCH_AircraftInfo.WeaponBay var12 = (MCH_AircraftInfo.WeaponBay) this.partWeaponBay.get(var10);
                    String[] weaponNames = var12.weaponName.split("\\s*/\\s*");
                    if (weaponNames.length <= 0) {
                        this.partWeaponBay.remove(var10);
                    } else {
                        ArrayList list = new ArrayList();
                        String[] arr$ = weaponNames;
                        int len$ = weaponNames.length;

                        for (int i$ = 0; i$ < len$; ++i$) {
                            String s = arr$[i$];
                            int id = this.getWeaponIdByName(s);
                            if (id >= 0) {
                                list.add(Integer.valueOf(id));
                            }
                        }

                        if (list.size() <= 0) {
                            this.partWeaponBay.remove(var10);
                        } else {
                            ((MCH_AircraftInfo.WeaponBay) this.partWeaponBay.get(var10)).weaponIds = (Integer[]) list.toArray(new Integer[0]);
                        }
                    }
                }

                for (var10 = 0; var10 < this.partTurretWeaponBay.size(); ++var10) {
                    MCH_AircraftInfo.WeaponBay var12 = (MCH_AircraftInfo.WeaponBay) this.partTurretWeaponBay.get(var10);
                    String[] weaponNames = var12.weaponName.split("\\s*/\\s*");
                    if (weaponNames.length <= 0) {
                        this.partTurretWeaponBay.remove(var10);
                    } else {
                        ArrayList list = new ArrayList();
                        String[] arr$ = weaponNames;
                        int len$ = weaponNames.length;

                        for (int i$ = 0; i$ < len$; ++i$) {
                            String s = arr$[i$];
                            int id = this.getWeaponIdByName(s);
                            if (id >= 0) {
                                list.add(Integer.valueOf(id));
                            }
                        }

                        if (list.size() <= 0) {
                            this.partTurretWeaponBay.remove(var10);
                        } else {
                            ((MCH_AircraftInfo.WeaponBay) this.partTurretWeaponBay.get(var10)).weaponIds = (Integer[]) list.toArray(new Integer[0]);
                        }
                    }
                }

                return true;
            }
        }
    }

    public int getInfo_MaxSeatNum() {
        return 30;
    }

    public int getNumSeatAndRack() {
        return this.seatList.size();
    }

    public int getNumSeat() {
        return this.mobSeatNum;
    }

    public int getNumRack() {
        return this.entityRackNum;
    }

    public float getMaxSpeed() {
        return 0.8F;
    }

    public float getMinRotationPitch() {
        return -89.9F;
    }

    public float getMaxRotationPitch() {
        return 80.0F;
    }

    public float getMinRotationRoll() {
        return -80.0F;
    }

    public float getMaxRotationRoll() {
        return 80.0F;
    }

    public int getDefaultMaxZoom() {
        return 1;
    }

    public boolean haveHatch() {
        return this.hatchList.size() > 0;
    }

    public boolean haveTurretWeaponBay() {
        return this.partTurretWeaponBay.size() > 0;
    }

    public boolean havePartCamera() {
        return this.cameraList.size() > 0;
    }

    public boolean havePartThrottle() {
        return this.partThrottle.size() > 0;
    }

    public MCH_AircraftInfo.WeaponSet getWeaponSetById(int id) {
        return id >= 0 && id < this.weaponSetList.size() ? (MCH_AircraftInfo.WeaponSet) this.weaponSetList.get(id) : null;
    }

    public String getWeaponSetNameById(int id) {
        return id >= 0 && id < this.weaponSetList.size() ? ((WeaponSet) this.weaponSetList.get(id)).type : null;
    }

    public MCH_AircraftInfo.Weapon getWeaponById(int id) {
        MCH_AircraftInfo.WeaponSet ws = this.getWeaponSetById(id);
        return ws != null ? (MCH_AircraftInfo.Weapon) ws.weapons.get(0) : null;
    }

    public int getWeaponIdByName(String s) {
        for (int i = 0; i < this.weaponSetList.size(); ++i) {
            if (((MCH_AircraftInfo.WeaponSet) this.weaponSetList.get(i)).type.equalsIgnoreCase(s)) {
                return i;
            }
        }

        return -1;
    }

    public MCH_AircraftInfo.Weapon getWeaponByName(String s) {
        for (int i = 0; i < this.weaponSetList.size(); ++i) {
            if (((MCH_AircraftInfo.WeaponSet) this.weaponSetList.get(i)).type.equalsIgnoreCase(s)) {
                return this.getWeaponById(i);
            }
        }

        return null;
    }

    public int getWeaponNum() {
        return this.weaponSetList.size();
    }

    public boolean isSurvivalPickupAllowed() {
        return this.survivalPickup != null ? this.survivalPickup : MCH_Config.EnableSurvivalVehiclePickup.prmBool;
    }

    public boolean requiresPickaxeForSurvivalPickup() {
        return this.breakableOnlyPickaxe != null ? this.breakableOnlyPickaxe : MCH_Config.BreakableOnlyPickaxe.prmBool;
    }

    private boolean parsePickupOption(String item, String data) {
        String value = data.trim();
        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException(item + " must be true or false: " + data);
        }
        return this.toBool(value);
    }

    public void loadItemData(String item, String data) {
        if (thermalProfiles.read(item, data)) return;
        if ("WeaponBarOrder".equalsIgnoreCase(item)) {
            weaponBarOrder = data;
            return;
        }
        if (item.compareTo("displayname") == 0) {
            this.displayName = data.trim();
        } else {
            String[] s;
            if (item.compareTo("adddisplayname") == 0) {
                s = data.split("\\s*,\\s*");
                if (s != null && s.length == 2) {
                    this.displayNameLang.put(s[0].trim(), s[1].trim());
                }
            } else if (item.equalsIgnoreCase("Category")) {
                this.category = data.toUpperCase().replaceAll("[,;:]", ".").replaceAll("[ \t]", "");
            } else if (item.equalsIgnoreCase("CanRide")) {
                this.canRide = this.toBool(data, true);
            } else if (item.equalsIgnoreCase("SurvivalPickup")) {
                this.survivalPickup = this.parsePickupOption(item, data);
            } else if (item.equalsIgnoreCase("BreakableOnlyPickaxe")) {
                this.breakableOnlyPickaxe = this.parsePickupOption(item, data);
            } else if (item.equalsIgnoreCase("MaxFuel")) {
                this.maxFuel = this.toInt(data, 0, 100000000);
            } else if (item.equalsIgnoreCase("FuelConsumption")) {
                this.fuelConsumption = this.toFloat(data, 0.0F, 10000.0F);
            } else if (item.equalsIgnoreCase("FuelSupplyRange")) {
                this.fuelSupplyRange = this.toFloat(data, 0.0F, 1000.0F);
            } else if (item.equalsIgnoreCase("AmmoSupplyRange")) {
                this.ammoSupplyRange = this.toFloat(data, 0.0F, 1000.0F);
            } else if (item.equalsIgnoreCase("RepairOtherVehicles")) {
                s = this.splitParam(data);
                if (s.length >= 1) {
                    this.repairOtherVehiclesRange = this.toFloat(s[0], 0.0F, 1000.0F);
                    if (s.length >= 2) {
                        this.repairOtherVehiclesValue = this.toInt(s[1], 0, 10000000);
                    }
                }
            } else if (item.equalsIgnoreCase("DestroyRewardSL")) {
                int[] range = parseDestroyRewardRange(data, this.destroyRewardSLMin, this.destroyRewardSLMax, "DestroyRewardSL");
                this.destroyRewardSLMin = range[0];
                this.destroyRewardSLMax = range[1];
            } else if (item.equalsIgnoreCase("DestroyRewardGE")) {
                int[] range = parseDestroyRewardRange(data, this.destroyRewardGEMin, this.destroyRewardGEMax, "DestroyRewardGE");
                this.destroyRewardGEMin = range[0];
                this.destroyRewardGEMax = range[1];
            } else if (item.equalsIgnoreCase("DestroyRewardRP") || item.equalsIgnoreCase("DestroyRewardRL")) {
                int[] range = parseDestroyRewardRange(data, this.destroyRewardRPMin, this.destroyRewardRPMax, item);
                this.destroyRewardRPMin = range[0];
                this.destroyRewardRPMax = range[1];
            } else if (item.equalsIgnoreCase("DestroyRewardSLMin")) {
                this.destroyRewardSLMin = parseDestroyRewardSingle(data, this.destroyRewardSLMin, "DestroyRewardSLMin");
            } else if (item.equalsIgnoreCase("DestroyRewardSLMax")) {
                this.destroyRewardSLMax = parseDestroyRewardSingle(data, this.destroyRewardSLMax, "DestroyRewardSLMax");
            } else if (item.equalsIgnoreCase("DestroyRewardGEMin")) {
                this.destroyRewardGEMin = parseDestroyRewardSingle(data, this.destroyRewardGEMin, "DestroyRewardGEMin");
            } else if (item.equalsIgnoreCase("DestroyRewardGEMax")) {
                this.destroyRewardGEMax = parseDestroyRewardSingle(data, this.destroyRewardGEMax, "DestroyRewardGEMax");
            } else if (item.equalsIgnoreCase("DestroyRewardRPMin") || item.equalsIgnoreCase("DestroyRewardRLMin")) {
                this.destroyRewardRPMin = parseDestroyRewardSingle(data, this.destroyRewardRPMin, item);
            } else if (item.equalsIgnoreCase("DestroyRewardRPMax") || item.equalsIgnoreCase("DestroyRewardRLMax")) {
                this.destroyRewardRPMax = parseDestroyRewardSingle(data, this.destroyRewardRPMax, item);
            } else if (item.equalsIgnoreCase("RadarType")) {
                try {
                    this.radarType = EnumRadarType.valueOf(data);
                } catch (Exception e) {
                    this.radarType = EnumRadarType.MODERN_AA;
                }
            } else if (item.equalsIgnoreCase("EnableRWR")) {
                hasRWR = this.toBool(data);
            } else if (item.equalsIgnoreCase("EnableRadar")) {
                this.enableRadar = this.toBool(data);
            } else if (item.equalsIgnoreCase("EnableMortarRadar")) {
                this.hasMortarRadar = this.toBool(data);
            } else if (item.equalsIgnoreCase("MortarRadarMaxDist")) {
                this.mortarRadarMaxDist = this.toDouble(data);
            } else if (item.equalsIgnoreCase("EnableBVR")) {
                this.enableBVR = this.toBool(data);
            } else if (item.equalsIgnoreCase("RadarMaxTargetRange")) {
                this.radarMaxTargetRange = this.toFloat(data, 50.0F, 20000.0F);
            } else if (item.equalsIgnoreCase("RadarMinScanAltitude")) {
                this.radarMinScanAltitude = this.toFloat(data, -256.0F, 4096.0F);
            } else if (item.equalsIgnoreCase("RadarMaxScanAltitude")) {
                this.radarMaxScanAltitude = this.toFloat(data, -256.0F, 4096.0F);
            } else if (item.equalsIgnoreCase("RadarSearchType")) {
                String mode = data.trim().toUpperCase(Locale.ROOT);
                mode = mode.replace(" ", "_");
                if (mode.equals("TWS") || mode.equals("GMTI_SRC") || mode.equals("GMTI_TWS")
                    || mode.equals("MULTI_SRC") || mode.equals("MULTI_TWS")) {
                    this.radarSearchType = mode;
                } else {
                    this.radarSearchType = "SRC";
                }
            } else if (item.equalsIgnoreCase("RadarTrackAzimuthDeg")) {
                this.radarTrackAzimuthDeg = this.toFloat(data, 0.0F, 360.0F);
            } else if (item.equalsIgnoreCase("RadarTrackElevationDeg")) {
                this.radarTrackElevationDeg = this.toFloat(data, 0.0F, 180.0F);
            } else if (item.equalsIgnoreCase("RadarRetargetCooldownTick")) {
                this.radarRetargetCooldownTick = this.toInt(data, 0, 12000);
            } else if (item.equalsIgnoreCase("RadarScanAzimuthDeg")) {
                this.radarScanAzimuthDeg = this.toFloat(data, 0.0F, 360.0F);
            } else if (item.equalsIgnoreCase("RadarPanelFillAlpha")) {
                this.radarPanelFillAlpha = this.toFloat(data, 0.0F, 1.0F);
            } else if (item.equalsIgnoreCase("RadarFollowTurretYaw")) {
                this.radarFollowTurretYaw = this.toBool(data);
            } else if (item.equalsIgnoreCase("RadarScanElevationDeg")) {
                this.radarScanElevationDeg = this.toFloat(data, 0.0F, 180.0F);
            } else if (item.equalsIgnoreCase("RadarScanTick")) {
                this.radarScanTick = this.toInt(data, 1, 1200);
            } else if (item.equalsIgnoreCase("RadarDetectChanceBase")) {
                this.radarDetectChanceBase = this.toFloat(data, 0.0F, 1.0F);
            } else if (item.equalsIgnoreCase("RadarGainFactor") || item.equalsIgnoreCase("GainFactor")) {
                s = this.splitParam(data);
                if (s.length >= 1) {
                    this.radarGainNearFactor = this.toFloat(s[0], 0.01F, 10.0F);
                }
                if (s.length >= 2) {
                    this.radarGainFarFactor = this.toFloat(s[1], 0.01F, 10.0F);
                }
            } else if (item.equalsIgnoreCase("RadarDetectionRangeFactor")) {
                float factor = this.toFloat(data);
                if (!Float.isFinite(factor) || factor <= 0.0F || factor > 1.0F) {
                    throw new IllegalArgumentException("RadarDetectionRangeFactor must be in (0, 1]: " + this.name);
                }
                this.radarDetectionRangeFactor = factor;
            } else if (item.equalsIgnoreCase("RadarRCSFactor")) {
                s = this.splitParam(data);
                if (s.length >= 1) {
                    this.radarRcsFrontFactor = this.toFloat(s[0], 0.01F, 10.0F);
                }
                if (s.length >= 2) {
                    this.radarRcsSideFactor = this.toFloat(s[1], 0.01F, 10.0F);
                }
                if (s.length >= 3) {
                    this.radarRcsRearFactor = this.toFloat(s[2], 0.01F, 10.0F);
                }
                if (s.length >= 4) {
                    this.radarRcsTimeFactor = this.toFloat(s[3], 0.01F, 10.0F);
                }
            } else if (item.equalsIgnoreCase("RadarRCSFrontFactor")) {
                this.radarRcsFrontFactor = this.toFloat(data, 0.01F, 10.0F);
            } else if (item.equalsIgnoreCase("RadarRCSSideFactor")) {
                this.radarRcsSideFactor = this.toFloat(data, 0.01F, 10.0F);
            } else if (item.equalsIgnoreCase("RadarRCSRearFactor")) {
                this.radarRcsRearFactor = this.toFloat(data, 0.01F, 10.0F);
            } else if (item.equalsIgnoreCase("RadarRCSTimeFactor")) {
                this.radarRcsTimeFactor = this.toFloat(data, 0.01F, 10.0F);
            } else if (item.equalsIgnoreCase("RadarContactHoldTick")) {
                this.radarContactHoldTick = this.toInt(data, 1, 1200);
            } else if (item.equalsIgnoreCase("RadarElevationReference")) {
                String mode = data.trim().toUpperCase(Locale.ROOT);
                this.radarElevationReference = mode.equals("AIRCRAFT") ? "AIRCRAFT" : "HORIZON";
            } else if (item.equalsIgnoreCase("RadarElevationCoverage")) {
                String mode = data.trim().toUpperCase(Locale.ROOT);
                if (mode.equals("FULL") || mode.equals("DOWN_ONLY")) {
                    this.radarElevationCoverage = mode;
                } else {
                    this.radarElevationCoverage = "UP_ONLY";
                }
            } else if (item.equalsIgnoreCase("HUDType")) {
                hudType = this.toInt(data);
            } else if (item.equalsIgnoreCase("WeaponGroupType")) {
                weaponGroupType = this.toInt(data);
            } else if (item.equalsIgnoreCase("ArmorExplosionDamageMultiplier")) {
                armorExplosionDamageMultiplier = this.toFloat(data);
            } else if (item.equalsIgnoreCase("ArmorMinExplosionDamage")) {
                armorMinExplosionDamage = this.toFloat(data, 0.0F, 1000000.0F);
            } else if (item.equalsIgnoreCase("HasPhotoelectricJammer")) {
                hasPhotoelectricJammer = this.toBool(data);
            } else if (item.equalsIgnoreCase("RWRType")) {
                // Stage policy: force DIGITAL only for current RWR implementation phase.
                this.rwrType = EnumRWRType.DIGITAL;
            } else if (item.equalsIgnoreCase("NameOnRWR")) {
                this.nameOnRWR = data.trim();
            } else if (item.equalsIgnoreCase("NameOnModernAARadar")) {
                nameOnModernAARadar = data.trim();
            } else if (item.equalsIgnoreCase("NameOnAdvancedAARadar")) {
                nameOnAdvancedAARadar = data.trim();
            } else if (item.equalsIgnoreCase("NameOnEarlyAARadar")) {
                nameOnEarlyAARadar = data.trim();
            } else if (item.equalsIgnoreCase("NameOnModernASRadar")) {
                nameOnModernASRadar = data.trim();
            } else if (item.equalsIgnoreCase("NameOnEarlyASRadar")) {
                nameOnEarlyASRadar = data.trim();
            } else if (item.equalsIgnoreCase("ExplosionSizeByCrash")) {
                explosionSizeByCrash = this.toInt(data, 0, 100);
            } else if (item.equalsIgnoreCase("ThrottleDownFactor")) {
                throttleDownFactor = this.toFloat(data, 0, 10);
            } else if (item.compareTo("itemid") == 0) {
                this.itemID = this.toInt(data, 0, '\uffff');
            } else if (item.compareTo("addtexture") == 0) {
                this.textureNameList.add(data.toLowerCase());
            } else if (item.compareTo("particlesscale") == 0) {
                this.particlesScale = this.toFloat(data, 0.0F, 50.0F);
            } else if (item.equalsIgnoreCase("EnableSeaSurfaceParticle")) {
                this.enableSeaSurfaceParticle = this.toBool(data);
            } else {
                Vec3 df;
                int c;
                float ry;
                float rz;
                int px;
                float py;
                float pz;
                if (item.equalsIgnoreCase("AddParticleSplash")) {
                    s = this.splitParam(data);
                    if (s.length >= 3) {
                        df = this.toVec3(s[0], s[1], s[2]);
                        c = s.length >= 4 ? this.toInt(s[3], 1, 100) : 2;
                        ry = s.length >= 5 ? this.toFloat(s[4]) : 2.0F;
                        rz = s.length >= 6 ? this.toFloat(s[5]) : 1.0F;
                        px = s.length >= 7 ? this.toInt(s[6], 1, 100000) : 80;
                        py = s.length >= 8 ? this.toFloat(s[7]) : 0.01F;
                        pz = s.length >= 9 ? this.toFloat(s[8]) : 0.0F;
                        this.particleSplashs.add(new MCH_AircraftInfo.ParticleSplash(df, c, ry, rz, px, py, pz));
                    }
                } else {
                    float w;
                    int var22;
                    float var26;
                    if (!item.equalsIgnoreCase("AddSearchLight") && !item.equalsIgnoreCase("AddFixedSearchLight") && !item.equalsIgnoreCase("AddSteeringSearchLight")) {
                        float var15;
                        if (item.equalsIgnoreCase("AddPartLightHatch")) {
                            s = this.splitParam(data);
                            if (s.length >= 6) {
                                var15 = s.length >= 7 ? this.toFloat(s[6], -1800.0F, 1800.0F) : 90.0F;
                                this.lightHatchList.add(new MCH_AircraftInfo.Hatch(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), var15, "light_hatch" + this.lightHatchList.size(), false));
                            }
                        } else {
                            int var16;
                            if (item.equalsIgnoreCase("AddRepellingHook")) {
                                s = this.splitParam(data);
                                if (s != null && s.length >= 3) {
                                    var16 = s.length >= 4 ? this.toInt(s[3], 1, 100000) : 10;
                                    this.repellingHooks.add(new MCH_AircraftInfo.RepellingHook(this.toVec3(s[0], s[1], s[2]), var16));
                                }
                            } else {
                                String[] var17;
                                float var18;
                                boolean var31;
                                if (item.equalsIgnoreCase("AddRack")) {
                                    //todo: fix addrack bug where it won't go up block with
                                    s = data.toLowerCase().split("\\s*,\\s*");
                                    if (s != null && s.length >= 7) {
                                        var17 = s[0].split("\\s*/\\s*");
                                        var18 = s.length >= 8 ? this.toFloat(s[7]) : 6.0F;
                                        ry = s.length >= 9 ? this.toFloat(s[8], 0.0F, 1000000.0F) : 20.0F;
                                        rz = s.length >= 10 ? this.toFloat(s[9]) : 0.0F;
                                        var26 = s.length >= 11 ? this.toFloat(s[10]) : 0.0F;
                                        var31 = s.length >= 12 ? this.toBool(s[11]) : false;
                                        this.entityRackList.add(new MCH_SeatRackInfo(var17, this.toDouble(s[1]), this.toDouble(s[2]), this.toDouble(s[3]), new MCH_AircraftInfo.CameraPosition(this.toVec3(s[4], s[5], s[6]).addVector(0.0D, 1.5D, 0.0D)), var18, ry, rz, var26, var31));
                                    }
                                } else if (item.equalsIgnoreCase("RideRack")) {
                                    s = this.splitParam(data);
                                    if (s.length >= 2) {
                                        MCH_AircraftInfo.RideRack var19 = new MCH_AircraftInfo.RideRack(s[0].trim().toLowerCase(), this.toInt(s[1], 1, 10000));
                                        this.rideRacks.add(var19);
                                    }
                                } else {
                                    Vec3 var20;
                                    boolean var25;
                                    boolean var34;
                                    boolean var37;
                                    if (!item.equalsIgnoreCase("AddSeat") && !item.equalsIgnoreCase("AddGunnerSeat") && !item.equalsIgnoreCase("AddFixRotSeat")) {
                                        if (item.equalsIgnoreCase("SetWheelPos")) {
                                            s = this.splitParam(data);
                                            if (s.length >= 4) {
                                                var15 = Math.abs(this.toFloat(s[0]));
                                                var18 = this.toFloat(s[1]);
                                                this.wheels.clear();

                                                for (var22 = 2; var22 < s.length; ++var22) {
                                                    this.wheels.add(new MCH_AircraftInfo.Wheel(Vec3.createVectorHelper((double) var15, (double) var18, (double) this.toFloat(s[var22]))));
                                                }

                                                Collections.sort(this.wheels, new Comparator<Wheel>() {
                                                    public int compare(MCH_AircraftInfo.Wheel arg0, MCH_AircraftInfo.Wheel arg1) {
                                                        return arg0.pos.zCoord > arg1.pos.zCoord ? -1 : 1;
                                                    }
                                                });
                                            }
                                        } else if (item.equalsIgnoreCase("ExclusionSeat")) {
                                            s = this.splitParam(data);
                                            if (s.length >= 2) {
                                                Integer[] var27 = new Integer[s.length];

                                                for (c = 0; c < var27.length; ++c) {
                                                    var27[c] = Integer.valueOf(this.toInt(s[c], 1, 10000) - 1);
                                                }

                                                this.exclusionSeatList.add(var27);
                                            }
                                        } else if (item.equalsIgnoreCase("HudProfile")) {
                                            this.hudProfile = VehicleHudProfile.parse(data, getDefaultHudProfile());
                                        } else if (item.compareTo("enablenightvision") == 0) {
                                            this.isEnableNightVision = this.toBool(data);
                                        } else if (item.compareTo("enableentityradar") == 0) {
                                            this.isEnableEntityRadar = this.toBool(data);
                                        } else if (item.equalsIgnoreCase("EnableEjectionSeat")) {
                                            this.isEnableEjectionSeat = this.toBool(data);
                                        } else if (item.equalsIgnoreCase("EnableParachuting")) {
                                            this.isEnableParachuting = this.toBool(data);
                                        } else if (item.equalsIgnoreCase("MobDropOption")) {
                                            s = this.splitParam(data);
                                            if (s.length >= 3) {
                                                this.mobDropOption.pos = this.toVec3(s[0], s[1], s[2]);
                                                this.mobDropOption.interval = s.length >= 4 ? this.toInt(s[3]) : 12;
                                            }
                                        } else if (item.equalsIgnoreCase("Width")) {
                                            this.bodyWidth = this.toFloat(data, 0.1F, 1000.0F);
                                        } else if (item.equalsIgnoreCase("Height")) {
                                            this.bodyHeight = this.toFloat(data, 0.1F, 1000.0F);
                                        } else if (item.compareTo("float") == 0) {
                                            this.isFloat = this.toBool(data);
                                        } else if (item.compareTo("floatoffset") == 0) {
                                            this.floatOffset = -this.toFloat(data);
                                        } else if (item.compareTo("gravity") == 0) {
                                            this.gravity = this.toFloat(data, -50.0F, 50.0F);
                                        } else if (item.compareTo("gravityinwater") == 0) {
                                            this.gravityInWater = this.toFloat(data, -50.0F, 50.0F);
                                        } else {
                                            boolean var28;
                                            if (item.compareTo("cameraposition") == 0) {
                                                s = data.split("\\s*,\\s*");
                                                if (s.length >= 3) {
                                                    this.alwaysCameraView = s.length >= 4 ? this.toBool(s[3]) : false;
                                                    var28 = s.length >= 5;
                                                    var18 = s.length >= 5 ? this.toFloat(s[4]) : 0.0F;
                                                    ry = s.length >= 6 ? this.toFloat(s[5]) : 0.0F;
                                                    this.cameraPosition.add(new MCH_AircraftInfo.CameraPosition(this.toVec3(s[0], s[1], s[2]), var28, var18, ry));
                                                }
                                            } else if (item.equalsIgnoreCase("UnmountPosition")) {
                                                s = data.split("\\s*,\\s*");
                                                if (s.length >= 3) {
                                                    this.unmountPosition = this.toVec3(s[0], s[1], s[2]);
                                                }
                                            } else if (item.equalsIgnoreCase("ThirdPersonDist")) {
                                                this.thirdPersonDist = toFloat(data, 4.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("TurretPosition")) {
                                                s = data.split("\\s*,\\s*");
                                                if (s.length >= 3) {
                                                    this.turretPosition = this.toVec3(s[0], s[1], s[2]);
                                                }
                                            } else if (item.equalsIgnoreCase("CameraRotationSpeed")) {
                                                this.cameraRotationSpeed = this.toFloat(data, 0.0F, 10000.0F);
                                            } else if (item.equalsIgnoreCase("TurretRotationSpeed")) {
                                                float speed = this.toFloat(data);
                                                this.turretRotationSpeed = Float.isFinite(speed)
                                                    ? Math.max(0.0F, speed) : DEFAULT_TURRET_ROTATION_SPEED;
                                            } else if (item.compareTo("regeneration") == 0) {
                                                this.regeneration = this.toBool(data);
                                            } else if (item.compareTo("speed") == 0) {
                                                this.speed = this.toFloat(data, 0.0F, this.getMaxSpeed());
                                            } else if (item.equalsIgnoreCase("EnableBack")) {
                                                this.enableBack = this.toBool(data);
                                            } else if (item.equalsIgnoreCase("MotionFactor")) {
                                                this.motionFactor = this.toFloat(data, 0.0F, 1.0F);
                                            } else if (item.equalsIgnoreCase("MobilityYawOnGround")) {
                                                this.mobilityYawOnGround = this.toFloat(data, 0.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("MobilityYaw")) {
                                                this.mobilityYaw = this.toFloat(data, 0.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("MobilityPitch")) {
                                                this.mobilityPitch = this.toFloat(data, 0.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("MobilityRoll")) {
                                                this.mobilityRoll = this.toFloat(data, 0.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("MinRotationPitch")) {
                                                this.limitRotation = true;
                                                this.minRotationPitch = this.toFloat(data, this.getMinRotationPitch(), 0.0F);
                                            } else if (item.equalsIgnoreCase("MaxRotationPitch")) {
                                                this.limitRotation = true;
                                                this.maxRotationPitch = this.toFloat(data, 0.0F, this.getMaxRotationPitch());
                                            } else if (item.equalsIgnoreCase("MinRotationRoll")) {
                                                this.limitRotation = true;
                                                this.minRotationRoll = this.toFloat(data, this.getMinRotationRoll(), 0.0F);
                                            } else if (item.equalsIgnoreCase("MaxRotationRoll")) {
                                                this.limitRotation = true;
                                                this.maxRotationRoll = this.toFloat(data, 0.0F, this.getMaxRotationRoll());
                                            } else if (item.compareTo("throttleupdown") == 0) {
                                                this.throttleUpDown = this.toFloat(data, 0.0F, 3.0F);
                                            } else if (item.equalsIgnoreCase("ThrottleUpDownOnEntity")) {
                                                this.throttleUpDownOnEntity = this.toFloat(data, 0.0F, 100000.0F);
                                            } else if (item.equalsIgnoreCase("Stealth")) {
                                                this.stealth = this.toFloat(data, 0.0F, 1.0F);
                                            } else if (item.equalsIgnoreCase("EntityWidth")) {
                                                this.entityWidth = this.toFloat(data, -100.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("EntityHeight")) {
                                                this.entityHeight = this.toFloat(data, -100.0F, 100.0F);
                                            } else if (item.equalsIgnoreCase("EntityPitch")) {
                                                this.entityPitch = this.toFloat(data, -360.0F, 360.0F);
                                            } else if (item.equalsIgnoreCase("EntityRoll")) {
                                                this.entityRoll = this.toFloat(data, -360.0F, 360.0F);
                                            } else if (item.equalsIgnoreCase("StepHeight")) {
                                                this.stepHeight = this.toFloat(data, 0.0F, 1000.0F);
                                            } else if (item.equalsIgnoreCase("CanMoveOnGround")) {
                                                this.canMoveOnGround = this.toBool(data);
                                            } else if (item.equalsIgnoreCase("CanRotOnGround")) {
                                                this.canRotOnGround = this.toBool(data);
                                            } else if (!item.equalsIgnoreCase("AddWeapon") && !item.equalsIgnoreCase("AddTurretWeapon")) {
                                                if (!item.equalsIgnoreCase("AddPartWeapon") && !item.equalsIgnoreCase("AddPartRotWeapon") && !item.equalsIgnoreCase("AddPartTurretWeapon") && !item.equalsIgnoreCase("AddPartTurretRotWeapon") && !item.equalsIgnoreCase("AddPartWeaponMissile")) {
                                                    if (item.equalsIgnoreCase("AddPartWeaponChild")) {
                                                        s = data.split("\\s*,\\s*");
                                                        if (s.length >= 5 && this.lastWeaponPart != null) {
                                                            var15 = s.length >= 6 ? this.toFloat(s[5]) : 0.0F;
                                                            MCH_AircraftInfo.PartWeaponChild var30 = new MCH_AircraftInfo.PartWeaponChild(this.lastWeaponPart.name, this.toBool(s[0]), this.toBool(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.lastWeaponPart.modelName + "_" + this.lastWeaponPart.child.size(), 0.0F, 0.0F, 0.0F, var15);
                                                            this.lastWeaponPart.child.add(var30);
                                                        }
                                                    } else if (item.compareTo("addrecipe") != 0 && item.compareTo("addshapelessrecipe") != 0) {
                                                        if (item.compareTo("maxhp") == 0) {
                                                            this.maxHp = this.toInt(data, 1, 100000);
                                                        } else if (item.compareTo("inventorysize") == 0) {
                                                            this.inventorySize = this.toInt(data, 0, 54);
                                                        } else if (item.compareTo("damagefactor") == 0) {
                                                            this.damageFactor = this.toFloat(data, 0.0F, 1.0F);
                                                        } else if (item.equalsIgnoreCase("SubmergedDamageHeight")) {
                                                            this.submergedDamageHeight = this.toFloat(data, -1000.0F, 1000.0F);
                                                        } else if (item.equalsIgnoreCase("ArmorDamageFactor")) {
                                                            this.armorDamageFactor = this.toFloat(data, 0.0F, 10000.0F);
                                                        } else if (item.equalsIgnoreCase("ArmorMinDamage")) {
                                                            this.armorMinDamage = this.toFloat(data, 0.0F, 1000000.0F);
                                                        } else if (item.equalsIgnoreCase("ArmorMaxDamage")) {
                                                            this.armorMaxDamage = this.toFloat(data, 0.0F, 1000000.0F);
                                                        } else if (item.equalsIgnoreCase("FlareType")) {
                                                            s = data.split("\\s*,\\s*");
                                                            this.flare.types = new int[s.length];

                                                            for (var16 = 0; var16 < s.length; ++var16) {
                                                                this.flare.types[var16] = this.toInt(s[var16], 1, 10);
                                                            }
                                                        } else if (item.equalsIgnoreCase("HasDIRCM")) {
                                                            this.hasDIRCM = this.toBool(data);
                                                        } else if (item.equalsIgnoreCase("FlareOption")) {
                                                            s = this.splitParam(data);
                                                            if (s.length >= 3) {
                                                                this.flare.pos = this.toVec3(s[0], s[1], s[2]);
                                                            }
                                                        } else if (item.equalsIgnoreCase("FlareCapacity")) {
                                                            this.flareCapacity = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("ChaffCapacity")) {
                                                            this.chaffCapacity = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("FlareReleaseCooldown")) {
                                                            this.flareReleaseCooldown = this.toInt(data, 1, 1200);
                                                        } else if (item.equalsIgnoreCase("ChaffReleaseCooldown")) {
                                                            this.chaffReleaseCooldown = this.toInt(data, 1, 1200);
                                                        } else if (item.equalsIgnoreCase("HasChaff")) {
                                                            if (this.chaff == null) {
                                                                this.chaff = new MCH_AircraftInfo.Chaff();
                                                            }
                                                        } else if (item.equalsIgnoreCase("ChaffOption")) {
                                                            s = this.splitParam(data);
                                                            if (s.length >= 3) {
                                                                if (this.chaff == null) {
                                                                    this.chaff = new MCH_AircraftInfo.Chaff();
                                                                }
                                                                this.chaff.pos = this.toVec3(s[0], s[1], s[2]);
                                                            }
                                                        } else if (item.equalsIgnoreCase("ChaffUseTime")) {
                                                            chaffUseTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("ChaffWaitTime")) {
                                                            chaffWaitTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("HasMaintenance")) {
                                                            maintenance = new MCH_AircraftInfo.Maintenance();
                                                        } else if (item.equalsIgnoreCase("MaintenanceUseTime")) {
                                                            maintenanceUseTime = this.toInt(data, 0, 100);
                                                        } else if (item.equalsIgnoreCase("MaintenanceWaitTime")) {
                                                            maintenanceWaitTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("EngineShutdownThreshold")) {
                                                            engineShutdownThreshold = this.toInt(data, 0, 100);
                                                        } else if (item.equalsIgnoreCase("HasAPS")) {
                                                            aps = new MCH_AircraftInfo.APS();
                                                        } else if (item.equalsIgnoreCase("APSUseTime")) {
                                                            apsUseTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("APSWaitTime")) {
                                                            apsWaitTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("APSRange")) {
                                                            apsRange = this.toInt(data, 0, 100);
                                                        } else if (item.equalsIgnoreCase("APSShots")) {
                                                            apsShots = this.toInt(data, 0, 1000);
                                                        } else if (item.equalsIgnoreCase("HasECMJammer")) {
                                                            ecmJammer = new ECMJammer();
                                                        } else if (item.equalsIgnoreCase("ECMJammerType")) {
                                                            ecmJammerType = this.toInt(data);
                                                        } else if (item.equalsIgnoreCase("ECMJammerUseTime")) {
                                                            ecmJammerUseTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("ECMJammerWaitTime")) {
                                                            ecmJammerWaitTime = this.toInt(data, 0, 10000);
                                                        } else if (item.equalsIgnoreCase("ECMJammerRange")) {
                                                            ecmJammerRange = this.toFloat(data, 0.0F, 10000.0F);
                                                        } else if (item.equalsIgnoreCase("Sound")) {
                                                            this.soundMove = data.toLowerCase();
                                                        } else if (item.equalsIgnoreCase("SoundRange")) {
                                                            this.soundRange = this.toFloat(data, 1.0F, 1000.0F);
                                                        } else if (item.equalsIgnoreCase("SoundVolume")) {
                                                            this.soundVolume = this.toFloat(data, 0.0F, 10.0F);
                                                        } else if (item.equalsIgnoreCase("SoundPitch")) {
                                                            this.soundPitch = this.toFloat(data, 0.0F, 10.0F);
                                                        } else if (item.equalsIgnoreCase("UAV")) {
                                                            this.isUAV = this.toBool(data);
                                                            this.isSmallUAV = false;
                                                        } else if (item.equalsIgnoreCase("SmallUAV")) {
                                                            this.isUAV = this.toBool(data);
                                                            this.isSmallUAV = true;
                                                        } else if (item.equalsIgnoreCase("TargetDrone")) {
                                                            this.isTargetDrone = this.toBool(data);
                                                        } else if (item.compareTo("autopilotrot") == 0) {
                                                            this.autoPilotRot = this.toFloat(data, -5.0F, 5.0F);
                                                        } else if (item.compareTo("ongroundpitch") == 0) {
                                                            this.onGroundPitch = -this.toFloat(data, -90.0F, 90.0F);
                                                        } else if (item.compareTo("enablegunnermode") == 0) {
                                                            this.isEnableGunnerMode = this.toBool(data);
                                                        } else if (item.compareTo("cangunnermovevehicle") == 0) {
                                                            this.canGunnerMoveVehicle = this.toBool(data);
                                                        } else if (item.compareTo("hideentity") == 0) {
                                                            this.hideEntity = this.toBool(data);
                                                        } else if (item.equalsIgnoreCase("SmoothShading")) {
                                                            this.smoothShading = this.toBool(data);
                                                        } else if (item.compareTo("concurrentgunnermode") == 0) {
                                                            this.isEnableConcurrentGunnerMode = this.toBool(data);
                                                        } else {
                                                            boolean var32;
                                                            if (!item.equalsIgnoreCase("AddPartWeaponBay") && !item.equalsIgnoreCase("AddPartSlideWeaponBay") && !item.equalsIgnoreCase("AddPartTurretWeaponBay")) {
                                                                if (item.compareTo("addparthatch") != 0 && item.compareTo("addpartslidehatch") != 0) {
                                                                    if (item.compareTo("addpartcanopy") != 0 && item.compareTo("addpartslidecanopy") != 0) {
                                                                        if (!item.equalsIgnoreCase("AddPartLG") && !item.equalsIgnoreCase("AddPartSlideRotLG") && !item.equalsIgnoreCase("AddPartLGRev") && !item.equalsIgnoreCase("AddPartLGHatch") && !item.equalsIgnoreCase("AddPartLGScale")) {
                                                                            if (item.equalsIgnoreCase("AddPartThrottle")) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length >= 7) {
                                                                                    var15 = s.length >= 8 ? this.toFloat(s[7]) : 0.0F;
                                                                                    var18 = s.length >= 9 ? this.toFloat(s[8]) : 0.0F;
                                                                                    ry = s.length >= 10 ? this.toFloat(s[9]) : 0.0F;
                                                                                    MCH_AircraftInfo.Throttle var40 = new MCH_AircraftInfo.Throttle(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "throttle" + this.partThrottle.size(), var15, var18, ry);
                                                                                    this.partThrottle.add(var40);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddPartRotation")) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length >= 7) {
                                                                                    var28 = s.length >= 8 ? this.toBool(s[7]) : true;
                                                                                    MCH_AircraftInfo.RotPart var46 = new MCH_AircraftInfo.RotPart(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), var28, "rotpart" + this.partRotPart.size());
                                                                                    this.partRotPart.add(var46);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddPartTurretRotation")) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length >= 6) {
                                                                                    var28 = s.length >= 7 ? this.toBool(s[6]) : true;
                                                                                    MCH_AircraftInfo.TurretRotPart var46 = new MCH_AircraftInfo.TurretRotPart(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), var28, "weaponrotpart" + this.partTurretRotPart.size());
                                                                                    this.partTurretRotPart.add(var46);
                                                                                }
                                                                            } else if (item.compareTo("addpartcamera") == 0) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length >= 3) {
                                                                                    var28 = s.length >= 4 ? this.toBool(s[3]) : true;
                                                                                    boolean var48 = s.length >= 5 ? this.toBool(s[4]) : false;
                                                                                    MCH_AircraftInfo.Camera var45 = new MCH_AircraftInfo.Camera(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, -1.0F, 0.0F, "camera" + this.cameraList.size(), var28, var48);
                                                                                    this.cameraList.add(var45);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddPartWheel")) {
                                                                                s = this.splitParam(data);
                                                                                if (s.length >= 3) {
                                                                                    var15 = s.length >= 4 ? this.toFloat(s[3], -1800.0F, 1800.0F) : 0.0F;
                                                                                    var18 = s.length >= 7 ? this.toFloat(s[4]) : 0.0F;
                                                                                    ry = s.length >= 7 ? this.toFloat(s[5]) : 1.0F;
                                                                                    rz = s.length >= 7 ? this.toFloat(s[6]) : 0.0F;
                                                                                    var26 = s.length >= 10 ? this.toFloat(s[7]) : this.toFloat(s[0]);
                                                                                    py = s.length >= 10 ? this.toFloat(s[8]) : this.toFloat(s[1]);
                                                                                    pz = s.length >= 10 ? this.toFloat(s[9]) : this.toFloat(s[2]);
                                                                                    this.partWheel.add(new MCH_AircraftInfo.PartWheel(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), var18, ry, rz, var15, var26, py, pz, "wheel" + this.partWheel.size()));
                                                                                    //TODO: define a boundingbox here
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddPartSteeringWheel")) {
                                                                                s = this.splitParam(data);
                                                                                if (s.length >= 7) {
                                                                                    this.partSteeringWheel.add(new MCH_AircraftInfo.PartWheel(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "steering_wheel" + this.partSteeringWheel.size()));
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddTrackRoller")) {


                                                                                //TODO: define a boundingbox here aswell
                                                                                s = this.splitParam(data);
                                                                                if (s.length >= 3) {
                                                                                    //caused tracked vehicles to stop working :(
                                                                                    //MCH_BoundingBox wheelBoundingBox = new MCH_BoundingBox((double)this.toFloat(s[0]), (double)this.toFloat(s[1]), (double)this.toFloat(s[2]), this.toFloat(s[3]), this.partTrackRoller.size(), 1); //xyz, height, damagefactor, we need a new boundingbox type for this to work correctly
                                                                                    //this.extraBoundingBox.add(wheelBoundingBox);
                                                                                    this.partTrackRoller.add(new MCH_AircraftInfo.TrackRoller(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), "track_roller" + this.partTrackRoller.size()));
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("AddCrawlerTrack")) {
                                                                                this.partCrawlerTrack.add(this.createCrawlerTrack(data, "crawler_track" + this.partCrawlerTrack.size()));
                                                                            } else if (item.equalsIgnoreCase("PivotTurnThrottle")) {
                                                                                this.pivotTurnThrottle = this.toFloat(data, 0.0F, 1.0F);
                                                                            } else if (item.equalsIgnoreCase("TrackRollerRot")) {
                                                                                this.trackRollerRot = this.toFloat(data, -10000.0F, 10000.0F);
                                                                            } else if (item.equalsIgnoreCase("PartWheelRot")) {
                                                                                this.partWheelRot = this.toFloat(data, -10000.0F, 10000.0F);
                                                                            } else if (item.compareTo("camerazoom") == 0) {
                                                                                this.cameraZoom = this.toInt(data, 1, 10);
                                                                            } else if (item.equalsIgnoreCase("DefaultFreelook")) {
                                                                                this.defaultFreelook = this.toBool(data);
                                                                            } else if (item.equalsIgnoreCase("BoundingBox")) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length == 5 || s.length == 6) {
                                                                                    //defines a custom boundingbox based on TXT, the last value is optional and is the damagefactor
                                                                                    var15 = s.length == 6 ? this.toFloat(s[5]) : 1.0F;
                                                                                    MCH_BoundingBox var49 = new MCH_BoundingBox(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), var15);
                                                                                    this.extraBoundingBox.add(var49);
                                                                                    if (var49.boundingBox.maxY > (double) this.markerHeight) {
                                                                                        this.markerHeight = (float) var49.boundingBox.maxY;
                                                                                    }
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(var49.boundingBox.maxX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(var49.boundingBox.minX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(var49.boundingBox.maxZ) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(var49.boundingBox.minZ) / 2.0D);
                                                                                    this.bbZmin = (float) Math.min(this.bbZmin, var49.boundingBox.minZ);
                                                                                    this.bbZmax = (float) Math.min(this.bbZmax, var49.boundingBox.maxZ);
                                                                                } else if (s.length >= 7) {
                                                                                    MCH_BoundingBox bb = new MCH_BoundingBox(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]),
                                                                                        this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]));
                                                                                    if (s.length >= 8) {
                                                                                        bb.setBoundingBoxType(EnumBoundingBoxType.valueOf(s[7]));
                                                                                    }
                                                                                    if (s.length >= 9) {
                                                                                        bb.setBoundingBoxName(s[8]);
                                                                                    }
                                                                                    this.extraBoundingBox.add(bb);
                                                                                    if (bb.boundingBox.maxY > (double) this.markerHeight) {
                                                                                        this.markerHeight = (float) bb.boundingBox.maxY;
                                                                                    }
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.maxX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.minX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.maxZ) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.minZ) / 2.0D);
                                                                                    this.bbZmin = (float) Math.min(this.bbZmin, bb.boundingBox.minZ);
                                                                                    this.bbZmax = (float) Math.min(this.bbZmax, bb.boundingBox.maxZ);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("BoundingERABox")) {
                                                                                s = data.split("\\s*,\\s*");
                                                                                if (s.length >= 11) {
                                                                                    MCH_BoundingBox bb = new MCH_BoundingBox(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]),
                                                                                        this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]));
                                                                                    bb.isERA = true;
                                                                                    bb.eraExplosion = this.toFloat(s[7], 0.0F, 100000.0F);
                                                                                    bb.setBoundingBoxType(EnumBoundingBoxType.valueOf(s[8].toUpperCase()));
                                                                                    bb.setBoundingBoxName(s[9]);
                                                                                    bb.eraMinDamage = this.toFloat(s[10], 0.0F, 100000.0F);
                                                                                    bb.eraActive = true;
                                                                                    this.extraBoundingBox.add(bb);
                                                                                    if (bb.boundingBox.maxY > (double) this.markerHeight) {
                                                                                        this.markerHeight = (float) bb.boundingBox.maxY;
                                                                                    }
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.maxX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.minX) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.maxZ) / 2.0D);
                                                                                    this.markerWidth = (float) Math.max(this.markerWidth, Math.abs(bb.boundingBox.minZ) / 2.0D);
                                                                                    this.bbZmin = (float) Math.min(this.bbZmin, bb.boundingBox.minZ);
                                                                                    this.bbZmax = (float) Math.min(this.bbZmax, bb.boundingBox.maxZ);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("RotorSpeed")) {
                                                                                this.rotorSpeed = this.toFloat(data, -10000.0F, 10000.0F);
                                                                                if ((double) this.rotorSpeed > 0.01D) {
                                                                                    this.rotorSpeed = (float) ((double) this.rotorSpeed - 0.01D);
                                                                                }

                                                                                if ((double) this.rotorSpeed < -0.01D) {
                                                                                    this.rotorSpeed = (float) ((double) this.rotorSpeed + 0.01D);
                                                                                }
                                                                            } else if (item.equalsIgnoreCase("OnGroundPitchFactor")) {
                                                                                this.onGroundPitchFactor = this.toFloat(data, 0.0F, 180.0F);
                                                                            } else if (item.equalsIgnoreCase("OnGroundRollFactor")) {
                                                                                this.onGroundRollFactor = this.toFloat(data, 0.0F, 180.0F);
                                                                            } else if (item.equalsIgnoreCase("ImpactAngleCoefficient")) {
                                                                                this.setImpactAngleCoefficient(data);
                                                                            } else if (item.equalsIgnoreCase("AddSign")) {
                                                                                s = this.splitParam(data);
                                                                                if (s.length >= 5) {
                                                                                    float sx = this.toFloat(s[0]);
                                                                                    float sy = this.toFloat(s[1]);
                                                                                    float sz = this.toFloat(s[2]);
                                                                                    String signName = s[3].trim();
                                                                                    float signSize = this.toFloat(s[4], 0.1F, 1000.0F);
                                                                                    boolean perspectiveScale = s.length < 6 || this.toBool(s[5], true);
                                                                                    this.signMarkers.add(new MCH_AircraftInfo.SignMarker(sx, sy, sz, signName, signSize, perspectiveScale));
                                                                                }
                                                                            }
                                                                        } else {
                                                                            s = data.split("\\s*,\\s*");
                                                                            MCH_AircraftInfo.LandingGear var42;
                                                                            if (item.equalsIgnoreCase("AddPartLGScale") && s.length >= 3) {
                                                                                var42 = new MCH_AircraftInfo.LandingGear(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, 0.0F, 0.0F, "lg" + this.landingGear.size(), 1.0F, false, false, true);
                                                                                this.landingGear.add(var42);
                                                                            } else if (!item.equalsIgnoreCase("AddPartSlideRotLG") && s.length >= 6) {
                                                                                var15 = s.length >= 7 ? this.toFloat(s[6], -180.0F, 180.0F) : 90.0F;
                                                                                var15 /= 90.0F;
                                                                                var42 = new MCH_AircraftInfo.LandingGear(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), "lg" + this.landingGear.size(), var15, item.equalsIgnoreCase("AddPartLgRev"), item.equalsIgnoreCase("AddPartLGHatch"), false);
                                                                                if (s.length >= 8) {
                                                                                    var42.enableRot2 = true;
                                                                                    var42.maxRotFactor2 = s.length >= 11 ? this.toFloat(s[10], -180.0F, 180.0F) : 90.0F;
                                                                                    var42.maxRotFactor2 /= 90.0F;
                                                                                    var42.rot2 = Vec3.createVectorHelper((double) this.toFloat(s[7]), (double) this.toFloat(s[8]), (double) this.toFloat(s[9]));
                                                                                }

                                                                                this.landingGear.add(var42);
                                                                            }

                                                                            if (item.equalsIgnoreCase("AddPartSlideRotLG") && s.length >= 9) {
                                                                                var15 = s.length >= 10 ? this.toFloat(s[9], -180.0F, 180.0F) : 90.0F;
                                                                                var15 /= 90.0F;
                                                                                var42 = new MCH_AircraftInfo.LandingGear(this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), this.toFloat(s[7]), this.toFloat(s[8]), "lg" + this.landingGear.size(), var15, false, false, false);
                                                                                var42.slide = Vec3.createVectorHelper((double) this.toFloat(s[0]), (double) this.toFloat(s[1]), (double) this.toFloat(s[2]));
                                                                                this.landingGear.add(var42);
                                                                            }
                                                                        }
                                                                    } else {
                                                                        s = data.split("\\s*,\\s*");
                                                                        var28 = item.compareTo("addpartslidecanopy") == 0;
                                                                        var22 = this.canopyList.size();
                                                                        if (var22 > 0) {
                                                                            --var22;
                                                                        }

                                                                        MCH_AircraftInfo.Canopy var35;
                                                                        if (var28) {
                                                                            if (s.length >= 3) {
                                                                                var35 = new MCH_AircraftInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, 0.0F, 0.0F, 90.0F, "canopy" + var22, var28);
                                                                                this.canopyList.add(var35);
                                                                                if (var22 == 0) {
                                                                                    var35 = new MCH_AircraftInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), 0.0F, 0.0F, 0.0F, 90.0F, "canopy", var28);
                                                                                    this.canopyList.add(var35);
                                                                                }
                                                                            }
                                                                        } else if (s.length >= 6) {
                                                                            var18 = s.length >= 7 ? this.toFloat(s[6], -180.0F, 180.0F) : 90.0F;
                                                                            var18 /= 90.0F;
                                                                            var35 = new MCH_AircraftInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), var18, "canopy" + var22, var28);
                                                                            this.canopyList.add(var35);
                                                                            if (var22 == 0) {
                                                                                var35 = new MCH_AircraftInfo.Canopy(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), var18, "canopy", var28);
                                                                                this.canopyList.add(var35);
                                                                            }
                                                                        }
                                                                    }
                                                                } else {
                                                                    var32 = item.compareTo("addpartslidehatch") == 0;
                                                                    var17 = data.split("\\s*,\\s*");
                                                                    var20 = null;
                                                                    MCH_AircraftInfo.Hatch var36;
                                                                    if (var32) {
                                                                        if (var17.length >= 3) {
                                                                            var36 = new MCH_AircraftInfo.Hatch(this.toFloat(var17[0]), this.toFloat(var17[1]), this.toFloat(var17[2]), 0.0F, 0.0F, 0.0F, 90.0F, "hatch" + this.hatchList.size(), var32);
                                                                            this.hatchList.add(var36);
                                                                        }
                                                                    } else if (var17.length >= 6) {
                                                                        ry = var17.length >= 7 ? this.toFloat(var17[6], -180.0F, 180.0F) : 90.0F;
                                                                        var36 = new MCH_AircraftInfo.Hatch(this.toFloat(var17[0]), this.toFloat(var17[1]), this.toFloat(var17[2]), this.toFloat(var17[3]), this.toFloat(var17[4]), this.toFloat(var17[5]), ry, "hatch" + this.hatchList.size(), var32);
                                                                        this.hatchList.add(var36);
                                                                    }
                                                                }
                                                            } else {
                                                                boolean isTurretBay = item.equalsIgnoreCase("AddPartTurretWeaponBay");
                                                                var32 = !isTurretBay && item.equalsIgnoreCase("AddPartSlideWeaponBay");
                                                                var17 = data.split("\\s*,\\s*");
                                                                var20 = null;
                                                                MCH_AircraftInfo.WeaponBay var33;
                                                                String modelPrefix = isTurretBay ? "weaponwb" : "wb";
                                                                List targetList = isTurretBay ? this.partTurretWeaponBay : this.partWeaponBay;
                                                                if (var32) {
                                                                    if (var17.length >= 4) {
                                                                        var33 = new MCH_AircraftInfo.WeaponBay(var17[0].trim().toLowerCase(), this.toFloat(var17[1]), this.toFloat(var17[2]), this.toFloat(var17[3]), 0.0F, 0.0F, 0.0F, 90.0F, modelPrefix + targetList.size(), var32);
                                                                        targetList.add(var33);
                                                                    }
                                                                } else if (var17.length >= 7) {
                                                                    ry = var17.length >= 8 ? this.toFloat(var17[7], -180.0F, 180.0F) : 90.0F;
                                                                    var33 = new MCH_AircraftInfo.WeaponBay(var17[0].trim().toLowerCase(), this.toFloat(var17[1]), this.toFloat(var17[2]), this.toFloat(var17[3]), this.toFloat(var17[4]), this.toFloat(var17[5]), this.toFloat(var17[6]), ry / 90.0F, modelPrefix + targetList.size(), var32);
                                                                    targetList.add(var33);
                                                                }
                                                            }
                                                        }
                                                    } else {
                                                        this.isShapedRecipe = item.compareTo("addrecipe") == 0;
                                                        this.recipeString.add(data.toUpperCase());
                                                    }
                                                } else {
                                                    s = data.split("\\s*,\\s*");
                                                    if (s.length >= 7) {
                                                        var15 = 0.0F;
                                                        var18 = 0.0F;
                                                        ry = 0.0F;
                                                        rz = 0.0F;
                                                        var34 = item.equalsIgnoreCase("AddPartRotWeapon") || item.equalsIgnoreCase("AddPartTurretRotWeapon");
                                                        var31 = item.equalsIgnoreCase("AddPartWeaponMissile");
                                                        var37 = item.equalsIgnoreCase("AddPartTurretWeapon") || item.equalsIgnoreCase("AddPartTurretRotWeapon");
                                                        if (var34) {
                                                            var15 = s.length >= 10 ? this.toFloat(s[7]) : 0.0F;
                                                            var18 = s.length >= 10 ? this.toFloat(s[8]) : 0.0F;
                                                            ry = s.length >= 10 ? this.toFloat(s[9]) : -1.0F;
                                                        } else {
                                                            rz = s.length >= 8 ? this.toFloat(s[7]) : 0.0F;
                                                        }

                                                        MCH_AircraftInfo.PartWeapon var41 = new MCH_AircraftInfo.PartWeapon(this.splitParamSlash(s[0].toLowerCase().trim()), var34, var31, this.toBool(s[1]), this.toBool(s[2]), this.toBool(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "weapon" + this.partWeapon.size(), var15, var18, ry, rz, var37);
                                                        this.lastWeaponPart = var41;
                                                        this.partWeapon.add(var41);
                                                    }
                                                }
                                            } else {
                                                s = data.split("\\s*,\\s*");
                                                String var29 = s[0].toLowerCase();
                                                if (s.length >= 4 && MCH_WeaponInfoManager.contains(var29)) {
                                                    float x = this.toFloat(s[1]);
                                                    float y = this.toFloat(s[2]);
                                                    float z = this.toFloat(s[3]);
                                                    var18 = s.length >= 5 ? this.toFloat(s[4]) : 0.0F;
                                                    ry = s.length >= 6 ? this.toFloat(s[5]) : 0.0F;
                                                    var25 = s.length >= 7 ? this.toBool(s[6]) : true;
                                                    px = s.length >= 8 ? this.toInt(s[7], 1, this.getInfo_MaxSeatNum()) - 1 : 0;
                                                    if (px <= 0) {
                                                        var25 = true;
                                                    }

                                                    py = s.length >= 9 ? this.toFloat(s[8]) : 0.0F;
                                                    py = MathHelper.wrapAngleTo180_float(py);
                                                    pz = s.length >= 10 ? this.toFloat(s[9]) : 0.0F;
                                                    w = s.length >= 11 ? this.toFloat(s[10]) : 0.0F;
                                                    float var44 = s.length >= 12 ? this.toFloat(s[11]) : 0.0F;
                                                    float var47 = s.length >= 13 ? this.toFloat(s[12]) : 0.0F;
                                                    float mx = s.length >= 14 ? this.toFloat(s[13]) : x;
                                                    float my = s.length >= 15 ? this.toFloat(s[14]) : y;
                                                    float mz = s.length >= 16 ? this.toFloat(s[15]) : z;
                                                    MCH_AircraftInfo.Weapon e = new MCH_AircraftInfo.Weapon(x, y, z, mx, my, mz, var18, ry, var25, px, py, pz, w, var44, var47, item.equalsIgnoreCase("AddTurretWeapon"));
                                                    if (var29.compareTo(this.lastWeaponType) != 0) {
                                                        this.weaponSetList.add(new MCH_AircraftInfo.WeaponSet(var29));
                                                        ++this.lastWeaponIndex;
                                                        this.lastWeaponType = var29;
                                                    }

                                                    ((MCH_AircraftInfo.WeaponSet) this.weaponSetList.get(this.lastWeaponIndex)).weapons.add(e);
                                                }
                                            }
                                        }
                                    } else {
                                        if (this.seatList.size() >= this.getInfo_MaxSeatNum()) {
                                            return;
                                        }

                                        s = this.splitParam(data);
                                        if (s.length < 3) {
                                            return;
                                        }

                                        var20 = this.toVec3(s[0], s[1], s[2]);
                                        MCH_SeatInfo var21;
                                        if (item.equalsIgnoreCase("AddSeat")) {
                                            boolean var23 = s.length >= 4 ? this.toBool(s[3]) : false;
                                            var21 = new MCH_SeatInfo(var20, var23);
                                            this.seatList.add(var21);
                                        } else {
                                            if (s.length >= 6) {
                                                MCH_AircraftInfo.CameraPosition var24 = new MCH_AircraftInfo.CameraPosition(this.toVec3(s[3], s[4], s[5]));
                                                var25 = s.length >= 7 ? this.toBool(s[6]) : false;
                                                if (item.equalsIgnoreCase("AddGunnerSeat")) {
                                                    if (s.length >= 9) {
                                                        var26 = this.toFloat(s[7], -90.0F, 90.0F);
                                                        py = this.toFloat(s[8], -90.0F, 90.0F);
                                                        if (var26 > py) {
                                                            pz = var26;
                                                            var26 = py;
                                                            py = pz;
                                                        }

                                                        var37 = s.length >= 10 ? this.toBool(s[9]) : false;
                                                        var21 = new MCH_SeatInfo(var20, true, var24, true, var25, false, 0.0F, 0.0F, var26, py, var37);
                                                    } else {
                                                        var21 = new MCH_SeatInfo(var20, true, var24, true, var25, false, 0.0F, 0.0F, false);
                                                    }
                                                } else {
                                                    var34 = s.length >= 9;
                                                    py = var34 ? this.toFloat(s[7]) : 0.0F;
                                                    pz = var34 ? this.toFloat(s[8]) : 0.0F;
                                                    boolean var39 = s.length >= 10 ? this.toBool(s[9]) : false;
                                                    var21 = new MCH_SeatInfo(var20, true, var24, true, var25, var34, py, pz, var39);
                                                }
                                            } else {
                                                var21 = new MCH_SeatInfo(var20, true, new MCH_AircraftInfo.CameraPosition(), false, false, false, 0.0F, 0.0F, false);
                                            }

                                            this.seatList.add(var21);
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        s = this.splitParam(data);
                        if (s.length >= 7) {
                            df = this.toVec3(s[0], s[1], s[2]);
                            c = this.hex2dec(s[3]);
                            var22 = this.hex2dec(s[4]);
                            rz = this.toFloat(s[5]);
                            var26 = this.toFloat(s[6]);
                            py = s.length >= 8 ? this.toFloat(s[7]) : 0.0F;
                            pz = s.length >= 9 ? this.toFloat(s[8]) : 0.0F;
                            w = s.length >= 10 ? this.toFloat(s[9]) : 0.0F;
                            boolean mnp = !item.equalsIgnoreCase("AddSearchLight");
                            boolean mxp = item.equalsIgnoreCase("AddSteeringSearchLight");
                            this.searchLights.add(new MCH_AircraftInfo.SearchLight(df, c, var22, rz, var26, mnp, py, pz, mxp, w));
                        }
                    }
                }
            }
        }

    }

    public MCH_AircraftInfo.CrawlerTrack createCrawlerTrack(String data, String name) {
        String[] s = this.splitParam(data);
        int PC = s.length - 3;
        boolean REV = this.toBool(s[0]);
        float LEN = this.toFloat(s[1], 0.001F, 1000.0F) * 0.9F;
        float Z = this.toFloat(s[2]);
        if (PC < 4) {
            return null;
        } else {
            double[] cx = new double[PC];
            double[] cy = new double[PC];

            for (int lp = 0; lp < PC; ++lp) {
                int dist = !REV ? lp : PC - lp - 1;
                String[] xy = this.splitParamSlash(s[3 + dist]);
                cx[lp] = (double) this.toFloat(xy[0]);
                cy[lp] = (double) this.toFloat(xy[1]);
            }

            ArrayList var21 = new ArrayList();
            var21.add(new MCH_AircraftInfo.CrawlerTrackPrm((float) cx[0], (float) cy[0]));
            double var22 = 0.0D;

            int c;
            for (c = 0; c < PC; ++c) {
                double pp = cx[(c + 1) % PC] - cx[c];
                double np = cy[(c + 1) % PC] - cy[c];
                var22 += Math.sqrt(pp * pp + np * np);
                double nr = var22;

                for (int nnr = 1; var22 >= (double) LEN; ++nnr) {
                    var21.add(new MCH_AircraftInfo.CrawlerTrackPrm((float) (cx[c] + pp * ((double) (LEN * (float) nnr) / nr)), (float) (cy[c] + np * ((double) (LEN * (float) nnr) / nr))));
                    var22 -= (double) LEN;
                }
            }

            for (c = 0; c < var21.size(); ++c) {
                MCH_AircraftInfo.CrawlerTrackPrm var24 = (MCH_AircraftInfo.CrawlerTrackPrm) var21.get((c + var21.size() - 1) % var21.size());
                MCH_AircraftInfo.CrawlerTrackPrm cp = (MCH_AircraftInfo.CrawlerTrackPrm) var21.get(c);
                MCH_AircraftInfo.CrawlerTrackPrm var25 = (MCH_AircraftInfo.CrawlerTrackPrm) var21.get((c + 1) % var21.size());
                float pr = (float) (Math.atan2((double) (var24.x - cp.x), (double) (var24.y - cp.y)) * 180.0D / 3.141592653589793D);
                float var26 = (float) (Math.atan2((double) (var25.x - cp.x), (double) (var25.y - cp.y)) * 180.0D / 3.141592653589793D);
                float ppr = (pr + 360.0F) % 360.0F;
                float var27 = var26 + 180.0F;
                if (((double) var27 < (double) ppr - 0.3D || (double) var27 > (double) ppr + 0.3D) && var27 - ppr < 100.0F && var27 - ppr > -100.0F) {
                    var27 = (var27 + ppr) / 2.0F;
                }

                cp.r = var27;
            }

            MCH_AircraftInfo.CrawlerTrack var23 = new MCH_AircraftInfo.CrawlerTrack(name);
            var23.len = LEN;
            var23.cx = cx;
            var23.cy = cy;
            var23.lp = var21;
            var23.z = Z;
            var23.side = Z >= 0.0F ? 1 : 0;
            return var23;
        }
    }

    // Rendering must not advance the skin rotation used when spawning vehicles.
    public String getTexturePath(String skin) {
        String texture = skin == null || skin.isEmpty() ? this.name : skin;
        return "textures/" + getDirectoryName() + "/" + texture + ".png";
    }

    public String getTextureName() {
        String s = (String) this.textureNameList.get(this.textureCount);
        this.textureCount = (this.textureCount + 1) % this.textureNameList.size();
        return s;
    }

    public String getNextTextureName(String base) {
        if (this.textureNameList.size() >= 2) {
            for (int i = 0; i < this.textureNameList.size(); ++i) {
                String s = (String) this.textureNameList.get(i);
                if (s.equalsIgnoreCase(base)) {
                    i = (i + 1) % this.textureNameList.size();
                    return (String) this.textureNameList.get(i);
                }
            }
        }

        return base;
    }

    protected VehicleHudProfile getDefaultHudProfile() {
        return VehicleHudProfile.forVehicle(this.name);
    }

    public void preReload() {
        this.armorMinExplosionDamage = 0.0F;
        this.radarDetectionRangeFactor = 1.0F;
        this.thermalProfiles.clear();
        this.survivalPickup = null;
        this.breakableOnlyPickaxe = null;
        this.textureNameList.clear();
        this.textureNameList.add(this.name);
        this.cameraList.clear();
        this.cameraPosition.clear();
        this.canopyList.clear();
        this.flare = new MCH_AircraftInfo.Flare();
        this.hatchList.clear();
        this.hudProfile = getDefaultHudProfile();
        this.turretRotationSpeed = DEFAULT_TURRET_ROTATION_SPEED;
        this.landingGear.clear();
        this.particleSplashs.clear();
        this.searchLights.clear();
        this.partThrottle.clear();
        this.partRotPart.clear();
        this.partCrawlerTrack.clear();
        this.partTrackRoller.clear();
        this.partWheel.clear();
        this.partSteeringWheel.clear();
        this.lightHatchList.clear();
        this.partWeapon.clear();
        this.partWeaponBay.clear();
        this.partTurretWeaponBay.clear();
        this.repellingHooks.clear();
        this.rideRacks.clear();
        this.seatList.clear();
        this.exclusionSeatList.clear();
        this.entityRackList.clear();
        this.extraBoundingBox.clear();
        this.weaponSetList.clear();
        weaponBarOrder = null;
        weaponBarIds = null;
        this.lastWeaponIndex = -1;
        this.lastWeaponType = "";
        this.lastWeaponPart = null;
        this.wheels.clear();
        this.unmountPosition = null;
        this.signMarkers.clear();

    }

    public class SignMarker {

        public final Vec3 pos;
        public final String signName;
        public final float size;
        public final boolean perspectiveScale;


        public SignMarker(float px, float py, float pz, String signName, float size, boolean perspectiveScale) {
            this.pos = Vec3.createVectorHelper((double)px, (double)py, (double)pz);
            this.signName = signName;
            this.size = size;
            this.perspectiveScale = perspectiveScale;
        }
    }

    public boolean canReloadItem(String item) {
        String[] ignoreItems = getCannotReloadItem();
        String[] arr$ = ignoreItems;
        int len$ = ignoreItems.length;

        for (int i$ = 0; i$ < len$; ++i$) {
            String s = arr$[i$];
            if (s.equalsIgnoreCase(item)) {
                return false;
            }
        }

        return true;
    }

    public boolean haveChaff() {
        return this.chaff != null;
    }

    public boolean haveMaintenance() {
        return this.maintenance != null;
    }

    public boolean haveAPS() {
        return this.aps != null;
    }

    public boolean haveECMJammer() {
        return this.ecmJammer != null;
    }

    public class RotPart extends MCH_AircraftInfo.DrawnPart {

        public final float rotSpeed;
        public final boolean rotAlways;


        public RotPart(float px, float py, float pz, float rx, float ry, float rz, float mr, boolean a, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.rotSpeed = mr;
            this.rotAlways = a;
        }
    }

    public class TurretRotPart extends MCH_AircraftInfo.DrawnPart {

        public final boolean rotAlways;


        public TurretRotPart(float px, float py, float pz, float rx, float ry, float rz, boolean a, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.rotAlways = a;
        }
    }

    public class Hatch extends MCH_AircraftInfo.DrawnPart {

        public final float maxRotFactor;
        public final float maxRot;
        public final boolean isSlide;


        public Hatch(float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
            super(px, py, pz, rx, ry, rz, name);
            this.maxRot = mr;
            this.maxRotFactor = this.maxRot / 90.0F;
            this.isSlide = slide;
        }
    }

    public class TrackRoller extends MCH_AircraftInfo.DrawnPart {

        final int side;


        public TrackRoller(float px, float py, float pz, String name) {
            super(px, py, pz, 0.0F, 0.0F, 0.0F, name);
            this.side = px >= 0.0F ? 1 : 0;
        }
    }

    public class LandingGear extends MCH_AircraftInfo.DrawnPart {

        public final float maxRotFactor;
        public final boolean reverse;
        public final boolean hatch;
        public final boolean scale;
        public Vec3 slide = null;
        public boolean enableRot2;
        public Vec3 rot2;
        public float maxRotFactor2;


        public LandingGear(float x, float y, float z, float rx, float ry, float rz, String model, float maxRotF, boolean rev, boolean isHatch, boolean isScale) {
            super(x, y, z, rx, ry, rz, model);
            this.maxRotFactor = maxRotF;
            this.enableRot2 = false;
            this.rot2 = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
            this.maxRotFactor2 = 0.0F;
            this.reverse = rev;
            this.hatch = isHatch;
            this.scale = isScale;
        }
    }

    public class PartWeaponChild extends MCH_AircraftInfo.DrawnPart {

        public final String[] name;
        public final boolean yaw;
        public final boolean pitch;
        public final float recoilBuf;


        public PartWeaponChild(String[] name, boolean y, boolean p, float px, float py, float pz, String modelName, float rx, float ry, float rz, float rb) {
            super(px, py, pz, rx, ry, rz, modelName);
            this.name = name;
            this.yaw = y;
            this.pitch = p;
            this.recoilBuf = rb;
        }
    }

    public class Canopy extends MCH_AircraftInfo.DrawnPart {

        public final float maxRotFactor;
        public final boolean isSlide;


        public Canopy(float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
            super(px, py, pz, rx, ry, rz, name);
            this.maxRotFactor = mr;
            this.isSlide = slide;
        }
    }

    public class SearchLight {

        public final int colorStart;
        public final int colorEnd;
        public final Vec3 pos;
        public final float height;
        public final float width;
        public final float angle;
        public final boolean fixDir;
        public final float yaw;
        public final float pitch;
        public final boolean steering;
        public final float stRot;


        public SearchLight(Vec3 pos, int cs, int ce, float h, float w, boolean fix, float y, float p, boolean st, float stRot) {
            this.colorStart = cs;
            this.colorEnd = ce;
            this.pos = pos;
            this.height = h;
            this.width = w;
            this.angle = (float) (Math.atan2((double) (w / 2.0F), (double) h) * 180.0D / 3.141592653589793D);
            this.fixDir = fix;
            this.steering = st;
            this.yaw = y;
            this.pitch = p;
            this.stRot = stRot;
        }
    }

    public class DrawnPart {

        public final Vec3 pos;
        public final Vec3 rot;
        public final String modelName;
        public IModelCustom model;


        public DrawnPart(float px, float py, float pz, float rx, float ry, float rz, String name) {
            this.pos = Vec3.createVectorHelper((double) px, (double) py, (double) pz);
            this.rot = Vec3.createVectorHelper((double) rx, (double) ry, (double) rz);
            this.modelName = name;
            this.model = null;
        }
    }

    public class Throttle extends MCH_AircraftInfo.DrawnPart {

        public final Vec3 slide;
        public final float rot2;


        public Throttle(float px, float py, float pz, float rx, float ry, float rz, float rot, String name, float px2, float py2, float pz2) {
            super(px, py, pz, rx, ry, rz, name);
            this.rot2 = rot;
            this.slide = Vec3.createVectorHelper((double) px2, (double) py2, (double) pz2);
        }
    }

    public class PartWeapon extends MCH_AircraftInfo.DrawnPart {

        public final String[] name;
        public final boolean rotBarrel;
        public final boolean isMissile;
        public final boolean hideGM;
        public final boolean yaw;
        public final boolean pitch;
        public final float recoilBuf;
        public final boolean turret;
        public List child;


        public PartWeapon(String[] name, boolean rotBrl, boolean missile, boolean hgm, boolean y, boolean p, float px, float py, float pz, String modelName, float rx, float ry, float rz, float rb, boolean turret) {
            super(px, py, pz, rx, ry, rz, modelName);
            this.name = name;
            this.rotBarrel = rotBrl;
            this.isMissile = missile;
            this.hideGM = hgm;
            this.yaw = y;
            this.pitch = p;
            this.recoilBuf = rb;
            this.child = new ArrayList();
            this.turret = turret;
        }
    }

    public class PartWheel extends MCH_AircraftInfo.DrawnPart {

        final float rotDir;
        final Vec3 pos2;


        public PartWheel(float px, float py, float pz, float rx, float ry, float rz, float rd, float px2, float py2, float pz2, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.rotDir = rd;
            this.pos2 = Vec3.createVectorHelper((double) px2, (double) py2, (double) pz2);
        }

        public PartWheel(float px, float py, float pz, float rx, float ry, float rz, float rd, String name) {
            this(px, py, pz, rx, ry, rz, rd, px, py, pz, name);
        }

        //public AxisAlignedBB getBoundingBox() {
        //   // Define a bounding box around pos2
        //   float size = 0.5F; // Adjust size to match wheel dimensions
        //   return AxisAlignedBB.getBoundingBox(
        //           pos2.xCoord - size, pos2.yCoord - size, pos2.zCoord - size,
        //           pos2.xCoord + size, pos2.yCoord + size, pos2.zCoord + size
        //   );
        //}

    }

    public class Camera extends MCH_AircraftInfo.DrawnPart {

        public final boolean yawSync;
        public final boolean pitchSync;


        public Camera(float px, float py, float pz, float rx, float ry, float rz, String name, boolean ys, boolean ps) {
            super(px, py, pz, rx, ry, rz, name);
            this.yawSync = ys;
            this.pitchSync = ps;
        }
    }

    public class Weapon {

        public final Vec3 pos;
        public final Vec3 muzzleFlashPos;
        public final float yaw;
        public final float pitch;
        public final boolean canUsePilot;
        public final int seatID;
        public final float defaultYaw;
        public final float minYaw;
        public final float maxYaw;
        public final float minPitch;
        public final float maxPitch;
        public final boolean turret;


        public Weapon(double x, double y, double z, double mx, double my, double mz, float yaw, float pitch, boolean canPirot, int seatId, float defy, float mny, float mxy, float mnp, float mxp, boolean turret) {
            this.pos = Vec3.createVectorHelper(x, y, z);
            this.muzzleFlashPos = Vec3.createVectorHelper(mx, my, mz);
            this.yaw = yaw;
            this.pitch = pitch;
            this.canUsePilot = canPirot;
            this.seatID = seatId;
            this.defaultYaw = defy;
            this.minYaw = mny;
            this.maxYaw = mxy;
            this.minPitch = mnp;
            this.maxPitch = mxp;
            this.turret = turret;
        }
    }

    public class WeaponSet {

        public final String type;
        public ArrayList weapons;


        public WeaponSet(String t) {
            this.type = t;
            this.weapons = new ArrayList();
        }
    }

    public class RepellingHook {

        final Vec3 pos;
        final int interval;


        public RepellingHook(Vec3 pos, int inv) {
            this.pos = pos;
            this.interval = inv;
        }
    }

    public class Wheel {

        public final float size;
        public final Vec3 pos;


        public Wheel(Vec3 v, float sz) {
            this.pos = v;
            this.size = sz;
        }

        public Wheel(Vec3 v) {
            this(v, 1.0F);
        }
    }

    public class Flare {

        public int[] types = new int[0];
        public Vec3 pos = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);


    }

    public class Chaff {

        public Vec3 pos = Vec3.createVectorHelper(0.0D, -0.5D, -3.0D);

    }

    public class Maintenance {

    }

    public class APS {

    }

    public class ECMJammer {

    }

    public class RideRack {

        public final String name;
        public final int rackID;


        public RideRack(String n, int id) {
            this.name = n;
            this.rackID = id;
        }
    }

    public int getThermalMaxFps(CameraPosition camera) {
        String fps = getThermalProfile(camera, -1).get("ThermalMaxFPS");
        return fps == null ? 30 : Integer.parseInt(fps);
    }

    public Map<String, String> getThermalProfile(CameraPosition camera, int seat) {
        return thermalProfiles.resolve(this.cameraPosition.indexOf(camera), seat);
    }

    public boolean isThermalEnabled(CameraPosition camera, int seat) {
        return thermalProfiles.isEnabled(this.cameraPosition.indexOf(camera), seat);
    }

    public class CameraPosition {

        public final Vec3 pos;
        public final boolean fixRot;
        public final float yaw;
        public final float pitch;


        public CameraPosition(Vec3 vec3, boolean fixRot, float yaw, float pitch) {
            this.pos = vec3;
            this.fixRot = fixRot;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public CameraPosition(Vec3 vec3) {
            this(vec3, false, 0.0F, 0.0F);
        }

        public CameraPosition() {
            this(Vec3.createVectorHelper(0.0D, 0.0D, 0.0D));
        }
    }

    public class WeaponBay extends MCH_AircraftInfo.DrawnPart {

        public final float maxRotFactor;
        public final boolean isSlide;
        private final String weaponName;
        public Integer[] weaponIds;


        public WeaponBay(String wn, float px, float py, float pz, float rx, float ry, float rz, float mr, String name, boolean slide) {
            super(px, py, pz, rx, ry, rz, name);
            this.maxRotFactor = mr;
            this.isSlide = slide;
            this.weaponName = wn;
            this.weaponIds = new Integer[0];
        }
    }

    public class ParticleSplash {

        public final int num;
        public final float acceleration;
        public final float size;
        public final Vec3 pos;
        public final int age;
        public final float motionY;
        public final float gravity;


        public ParticleSplash(Vec3 v, int nm, float siz, float acc, int ag, float my, float gr) {
            this.num = nm;
            this.pos = v;
            this.size = siz;
            this.acceleration = acc;
            this.age = ag;
            this.motionY = my;
            this.gravity = gr;
        }
    }

    public class CrawlerTrack extends MCH_AircraftInfo.DrawnPart {

        public float len = 0.35F;
        public double[] cx;
        public double[] cy;
        public List lp;
        public float z;
        public int side;


        public CrawlerTrack(String name) {
            super(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, name);
        }
    }

    public class CrawlerTrackPrm {

        float x;
        float y;
        float nx;
        float ny;
        float r;


        public CrawlerTrackPrm(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }
}
