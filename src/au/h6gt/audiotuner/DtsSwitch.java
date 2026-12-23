package au.h6gt.audiotuner;

import android.os.IBinder;
import java.lang.reflect.Method;
import java.util.EnumSet;

public final class DtsSwitch {
    enum Scope {
        MODE, BASS, MID, TREBLE, CENTER, SPATIAL, TRUBASS, LIMITER,
        FRONT_DELAY, REAR_DELAY, BALANCE, FADE, ALL_DELAYS, FOCUS_POS, SPEED_COMP,
        INPUT_GAIN, ALE_DYN, TRUBASS_REAR_SUB, AUTO_LEVELER, ALE_MASTER;

        static int paramCount(String[] args) {
            int n = args.length;
            if (n == 36 || n == 30 || n == 23 || n == 20) return n - 1;
            if (n == 35 && !"0".equals(args[34]) && !"1".equals(args[34])) return 34;
            return n;
        }

        static EnumSet<Scope> parse(String[] args) {
            int n = args.length;
            int pCount = paramCount(args);
            String raw = null;
            if (pCount < n) {
                raw = args[n - 1];
            } else if (n != 19 && n != 22 && n != 29 && n != 34 && n != 35) {
                throw new IllegalArgumentException("Invalid arg count: " + n);
            }
            if (raw == null) return EnumSet.allOf(Scope.class);
            if (raw.isEmpty()) throw new IllegalArgumentException("Empty scope");
            EnumSet<Scope> result = EnumSet.noneOf(Scope.class);
            for (String scope : raw.split(",")) result.add(valueOf(scope));
            return result;
        }
    }

    // First 19 args:: mode bassHz bassQ bassDb midHz midQ midDb trebHz trebQ trebDb
    //            centerFocus phantom outMode truBassFront frDelayMs rrDelayMs aleOn aleLimDb centerMode
    public static void main(String[] args) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder carBinder = (IBinder) sm.getMethod("getService", String.class)
                    .invoke(null, "aptivcar_service");
            if (carBinder == null) throw new IllegalStateException("aptivcar_service not found");

            Class<?> iCarStub = Class.forName("aptiv.car.IAptivCar$Stub");
            Object iCar = iCarStub.getMethod("asInterface", IBinder.class).invoke(null, carBinder);
            IBinder audioBinder = (IBinder) iCar.getClass()
                    .getMethod("getAptivCarService", String.class)
                    .invoke(iCar, "aptivcaraudioservice");
            if (audioBinder == null) throw new IllegalStateException("aptivcaraudioservice not found");

            Class<?> iAudioStub = Class.forName("aptiv.car.audio.IAptivCarAudio$Stub");
            Object iAudio = iAudioStub.getMethod("asInterface", IBinder.class).invoke(null, audioBinder);

            if (args.length > 0 && "--read".equals(args[0])) {
                Method getDelay = iAudio.getClass().getMethod("getSpeakerDelay", int.class);
                int bal = (Integer) iAudio.getClass().getMethod("getAudioBalance").invoke(iAudio);
                int fadeVal = (Integer) iAudio.getClass().getMethod("getAudioFade").invoke(iAudio);
                int scv = (Integer) iAudio.getClass().getMethod("getSpeedCompensation").invoke(iAudio);
                System.out.printf(java.util.Locale.US,
                        "READ %.2f %.2f %.2f %.2f %.2f %.2f %d %d %d%n",
                        (Float) getDelay.invoke(iAudio, 0),
                        (Float) getDelay.invoke(iAudio, 1),
                        (Float) getDelay.invoke(iAudio, 2),
                        (Float) getDelay.invoke(iAudio, 3),
                        (Float) getDelay.invoke(iAudio, 4),
                        (Float) getDelay.invoke(iAudio, 5),
                        bal, fadeVal, scv);
                return;
            }

            if (args.length > 0 && "--mode-bal".equals(args[0])) {
                if (args.length != 3) throw new IllegalArgumentException("Usage: --mode-bal <sourceType> <gainDb>");
                int srcType = Integer.parseInt(args[1]);
                float gainDb = Float.parseFloat(args[2]);
                if (srcType < 0 || srcType > 6) throw new IllegalArgumentException("sourceType out of range: " + srcType);
                if (gainDb < -60.0f || gainDb > 0.0f) throw new IllegalArgumentException("gainDb out of range [-60, 0]: " + gainDb);
                Method setTuning = iAudio.getClass().getMethod(
                        "setTuningCommand",
                        int.class, int.class,
                        float.class, float.class, float.class, float.class,
                        float.class, float.class, float.class, float.class);
                int modeBalCmd = enumOrd("TUNING_CMD_AUDIO_MODE_BALANCE", 5);
                cmd(setTuning, iAudio, modeBalCmd, 2, (float) srcType, gainDb, 0f, 0f, 0f, 0f, 0f, 0f);
                System.out.println("Sent mode balance: sourceType=" + srcType + " gainDb=" + gainDb);
                return;
            }

            if (args.length > 0 && "--cmd".equals(args[0])) {
                if (args.length < 3 || args.length > 4) throw new IllegalArgumentException("Usage: --cmd <TUNING_CMD_NAME> <f1> [f2]");
                int ord = enumOrd(args[1], -1);
                float f1 = Float.parseFloat(args[2]);
                float f2 = (args.length == 4) ? Float.parseFloat(args[3]) : 0f;
                int cnt = (args.length == 4) ? 2 : 1;
                Method setTuning = iAudio.getClass().getMethod(
                        "setTuningCommand",
                        int.class, int.class,
                        float.class, float.class, float.class, float.class,
                        float.class, float.class, float.class, float.class);
                cmd(setTuning, iAudio, ord, cnt, f1, f2, 0f, 0f, 0f, 0f, 0f, 0f);
                System.out.println("Sent raw cmd: " + args[1] + " #" + ord);
                return;
            }

            EnumSet<Scope> scopes = Scope.parse(args);
            int pCount = Scope.paramCount(args);
            int mode = (pCount > 0) ? Integer.parseInt(args[0]) : 2;
            float bassHz = (pCount > 1) ? Float.parseFloat(args[1]) : 20f;
            float bassQ = (pCount > 2) ? Float.parseFloat(args[2]) : 0.1f;
            float bassDb = (pCount > 3) ? Float.parseFloat(args[3]) : 0f;
            float midHz = (pCount > 4) ? Float.parseFloat(args[4]) : 200f;
            float midQ = (pCount > 5) ? Float.parseFloat(args[5]) : 0.1f;
            float midDb = (pCount > 6) ? Float.parseFloat(args[6]) : 0f;
            float trebHz = (pCount > 7) ? Float.parseFloat(args[7]) : 1000f;
            float trebQ = (pCount > 8) ? Float.parseFloat(args[8]) : 0.1f;
            float trebDb = (pCount > 9) ? Float.parseFloat(args[9]) : 0f;
            int centerFocus = (pCount > 10) ? Integer.parseInt(args[10]) : 0;
            int phantom = (pCount > 11) ? Integer.parseInt(args[11]) : 0;
            int outMode = (pCount > 12) ? Integer.parseInt(args[12]) : 0;
            int truBass = (pCount > 13) ? Integer.parseInt(args[13]) : 0;
            float frDelay = (pCount > 14) ? Float.parseFloat(args[14]) : 0f;
            float rrDelay = (pCount > 15) ? Float.parseFloat(args[15]) : 0f;
            int aleOn = (pCount > 16) ? Integer.parseInt(args[16]) : 1;
            float aleLim = (pCount > 17) ? Float.parseFloat(args[17]) : -3f;
            int centerMode = (pCount > 18) ? Integer.parseInt(args[18]) : 1;
            float focusGain = (pCount > 19) ? Float.parseFloat(args[19]) : 0.5f;
            int balance = (pCount > 20) ? Integer.parseInt(args[20]) : 0;
            int fade = (pCount > 21) ? Integer.parseInt(args[21]) : 0;
            float flDelay = (pCount > 22) ? Float.parseFloat(args[22]) : 0f;
            float rlDelay = (pCount > 23) ? Float.parseFloat(args[23]) : 0f;
            float centerDelay = (pCount > 24) ? Float.parseFloat(args[24]) : 0f;
            float subDelay = (pCount > 25) ? Float.parseFloat(args[25]) : 0f;
            int frontFocus = (pCount > 26) ? Integer.parseInt(args[26]) : 0;
            int rearFocus = (pCount > 27) ? Integer.parseInt(args[27]) : 0;
            int speedComp = (pCount > 28) ? Integer.parseInt(args[28]) : -1;
            float inputGain = (pCount > 29) ? Float.parseFloat(args[29]) : 1.0f;
            float aleRef = (pCount > 30) ? Float.parseFloat(args[30]) : -3.0f;
            float aleSmooth = (pCount > 31) ? Float.parseFloat(args[31]) : 0.3f;
            int truBassRear = (pCount > 32) ? Integer.parseInt(args[32]) : 0;
            int truBassSub = (pCount > 33) ? Integer.parseInt(args[33]) : 0;
            int autoLeveler = (pCount > 34) ? Integer.parseInt(args[34]) : 1;

            Method setTuning = iAudio.getClass().getMethod(
                    "setTuningCommand",
                    int.class, int.class,
                    float.class, float.class, float.class, float.class,
                    float.class, float.class, float.class, float.class);

            int eqCmd = enumOrd("TUNING_CMD_AUDIO_EQ_PARAMS", 1);
            int dtsModeCmd = enumOrd("TUNING_CMD_DTS_LISTEN_MODE", 22);
            int focusEnCmd = enumOrd("TUNING_CMD_ENABLE_DTS_FOCUS_POS", 32);
            int focusGainCmd = enumOrd("TUNING_CMD_DTS_FOCUS_GAIN", 26);
            int centerModeCmd = enumOrd("TUNING_CMD_ENABLE_DTS_CENTER_MODE", 36);
            int phantomCmd = enumOrd("TUNING_CMD_ENABLE_DTS_PHANTOM_SPEAKER", 33);
            int outModeCmd = enumOrd("TUNING_CMD_ENABLE_DTS_OUT_MODE", 35);
            int truBassCmd = enumOrd("TUNING_CMD_ENABLE_DTS_TRUE_BASS_POS", 31);
            int aleEnCmd = enumOrd("TUNING_CMD_ENABLE_ALE_CONTROL", 27);
            int aleHeadroomCmd = enumOrd("TUNING_CMD_ALE_HEAD_ROOM_LEVEL", 9);
            int aleLimCmd = enumOrd("TUNING_CMD_ALE_LIM_TARGET_LEVEL", 16);
            int inputGainCmd = enumOrd("TUNING_CMD_DTS_INPUT_GAIN", 21);
            int aleRefCmd = enumOrd("TUNING_CMD_ALE_REF_LEVEL", 8);
            int aleSmoothCmd = enumOrd("TUNING_CMD_ALE_CONTOL_SMOOTH_TIME", 20);
            int autoLevelerCmd = enumOrd("TUNING_CMD_ENABLE_AUTO_LEVELER", 28);

            if (scopes.contains(Scope.MODE)) {
                cmd(setTuning, iAudio, dtsModeCmd, 1, (float) mode, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.BASS)) {
                cmd(setTuning, iAudio, eqCmd, 4, 0f, bassHz, bassQ, bassDb, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.MID)) {
                cmd(setTuning, iAudio, eqCmd, 4, 1f, midHz, midQ, midDb, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.TREBLE)) {
                cmd(setTuning, iAudio, eqCmd, 4, 2f, trebHz, trebQ, trebDb, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.CENTER)) {
                cmd(setTuning, iAudio, centerModeCmd, 1, (float) centerMode, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.SPATIAL)) {
                cmd(setTuning, iAudio, focusEnCmd, 2, 2f, (float) centerFocus, 0f, 0f, 0f, 0f, 0f, 0f);
                if (centerFocus == 1) {
                    cmd(setTuning, iAudio, focusGainCmd, 2, 2f, focusGain, 0f, 0f, 0f, 0f, 0f, 0f);
                }
                cmd(setTuning, iAudio, phantomCmd, 1, (float) phantom, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
                cmd(setTuning, iAudio, outModeCmd, 1, (float) outMode, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.TRUBASS)) {
                cmd(setTuning, iAudio, truBassCmd, 2, 0f, (float) truBass, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.ALE_MASTER)) {
                cmd(setTuning, iAudio, aleEnCmd, 1, (float) aleOn, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
                cmd(setTuning, iAudio, aleHeadroomCmd, 1, -24.0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.LIMITER)) {
                cmd(setTuning, iAudio, aleLimCmd, 1, aleLim, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.ALL_DELAYS) || scopes.contains(Scope.FRONT_DELAY) || scopes.contains(Scope.REAR_DELAY)) {
                Method setDelay = iAudio.getClass().getMethod("setSpeakerDelay", int.class, float.class);
                if (scopes.contains(Scope.ALL_DELAYS)) {
                    setDelay.invoke(iAudio, 0, flDelay);
                    setDelay.invoke(iAudio, 1, frDelay);
                    setDelay.invoke(iAudio, 2, rlDelay);
                    setDelay.invoke(iAudio, 3, rrDelay);
                    setDelay.invoke(iAudio, 4, centerDelay);
                    setDelay.invoke(iAudio, 5, subDelay);
                } else {
                    if (scopes.contains(Scope.FRONT_DELAY)) setDelay.invoke(iAudio, 1, frDelay);
                    if (scopes.contains(Scope.REAR_DELAY)) setDelay.invoke(iAudio, 3, rrDelay);
                }
            }

            if (scopes.contains(Scope.FOCUS_POS)) {
                cmd(setTuning, iAudio, focusEnCmd, 2, 0f, (float) frontFocus, 0f, 0f, 0f, 0f, 0f, 0f);
                cmd(setTuning, iAudio, focusEnCmd, 2, 1f, (float) rearFocus, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            if (scopes.contains(Scope.BALANCE)) {
                iAudio.getClass().getMethod("setAudioBalance", int.class).invoke(iAudio, balance);
            }
            if (scopes.contains(Scope.FADE)) {
                iAudio.getClass().getMethod("setAudioFade", int.class).invoke(iAudio, fade);
            }
            if (scopes.contains(Scope.SPEED_COMP) && speedComp >= 0) {
                iAudio.getClass().getMethod("setSpeedCompensation", int.class).invoke(iAudio, speedComp);
            }
            if (scopes.contains(Scope.INPUT_GAIN)) {
                cmd(setTuning, iAudio, inputGainCmd, 1, inputGain, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.ALE_DYN)) {
                cmd(setTuning, iAudio, aleRefCmd, 1, aleRef, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
                cmd(setTuning, iAudio, aleSmoothCmd, 1, aleSmooth, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.TRUBASS_REAR_SUB)) {
                cmd(setTuning, iAudio, truBassCmd, 2, 1f, (float) truBassRear, 0f, 0f, 0f, 0f, 0f, 0f);
                cmd(setTuning, iAudio, truBassCmd, 2, 2f, (float) truBassSub, 0f, 0f, 0f, 0f, 0f, 0f);
            }
            if (scopes.contains(Scope.AUTO_LEVELER)) {
                cmd(setTuning, iAudio, autoLevelerCmd, 1, (float) autoLeveler, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
            }

            System.out.println("Sent DTS config: mode=" + mode);
        } catch (Throwable t) {
            t.printStackTrace(System.out);
        }
    }

    private static void cmd(Method m, Object target, int cmd, int count,
            float f1, float f2, float f3, float f4, float f5, float f6, float f7, float f8)
            throws Exception {
        System.out.println(names[cmd] + " #" + cmd + " " + java.util.Arrays.toString(
                java.util.Arrays.copyOf(new float[]{f1,f2,f3,f4,f5,f6,f7,f8}, count)));
        m.invoke(target, cmd, count, f1, f2, f3, f4, f5, f6, f7, f8);
    }

    private static final String[] names = new String[42];

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int enumOrd(String name, int expected) throws ClassNotFoundException {
        Class<? extends Enum> cls = (Class<? extends Enum>) Class.forName(
                "aptiv.car.audio.AptivCarAudioManager$TuningCommands");
        int actual = Enum.valueOf(cls, name).ordinal();
        if (expected >= 0 && actual != expected) throw new IllegalStateException(name + " unexpected ordinal " + actual);
        names[actual] = name;
        return actual;
    }
}
