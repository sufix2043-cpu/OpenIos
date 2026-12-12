// Идентификатор лицензии SPDX: GPL-3.0 или более поздняя версия

пакет dev.idroid.panel;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Аппаратный рендеринг (gpu/README.md): хост-процесс этого приложения, помимо iOS.
 * Пакет содержит его в виде трех нативных библиотек, единственного места, где приложение может выполнить команду.
 * файл из: libgpuhost.so (хост графического процессора), libreims_vgpu.so (библиотека, содержащая информацию об устройстве)
 * из) и libreims_vgpu_compile.so (вспомогательный файл для компиляции шейдеров библиотеки). Со стороны iOS,
 * Пакет Metal входит в состав пакета и устанавливается в корневой каталог при каждой загрузке, поэтому
 * Оба конца всегда представляют собой одну конструкцию.
 */
final class Gpu {
    private static final String TAG = "iDroid";
    /** Сокет хоста в абстрактном пространстве имен: подключение могут осуществлять только процессы этого приложения. */
    private static final String SOCKET = "@dev.idroid.panel.gpu";
    /** Комплектация Metal: для телефона, часов и macOS (расположение разделов Contents/MacOS). */
    private static final String BUNDLE = "assets/gpu/reims-graphics.bundle/";
    private static final String WATCH_BUNDLE = "assets/gpu-watch/reims-graphics.bundle/";
    private static final String MAC_BUNDLE = "assets/gpu-mac/reims-graphics.bundle/";
    /** Основной графический процессор, поскольку он входит в состав пакета. */
    static final String HOST = "libgpuhost.so";
    static final String[] PROGRAMS = {HOST, "libreims_vgpu_compile.so", "libidroidrelay.so"};

    private Gpu() { }

    /**
     * Mesa's Turnip и компоненты, которые его загружают (драйвер scripts/build-gpu.sh; gpu/README.md), где
     * Пакет содержит их: драйвер, который использует хост, через libidroid_vulkan.so и
     * libadrenotools (gpu-host --driver), где собственный драйвер устройства находится ниже минимального уровня metal2vulkan,
     * как у Qualcomm для Adreno 740 (без shaderInt64).
     */
    static final String TURNIP = "libvulkan_freedreno.so";
    private static final String SHIM = "libidroid_vulkan.so";
    /** Рядом с корневым каталогом: драйвер, который использовал последний хост, принявший устройство, "turnip" или "system". */
    private static final String DRIVER = "gpu-driver";

    enum TurnipMode {
        SAFE(R.string.settings_turnip_safe, "TU_DEBUG=noubwc"),
        UBWC_HINT(R.string.settings_turnip_ubwc_hint, "TU_DEBUG=", "FD_DEV_FEATURES=enable_tp_ubwc_flag_hint=1"),
        UBWC(R.string.settings_turnip_ubwc, "TU_DEBUG="),
        SYSMEM(R.string.settings_turnip_sysmem, "TU_DEBUG=sysmem,noubwc");

        private static final String PREF = "turnip_mode";
        final int label;
        private final String[] env;

        TurnipMode(int label, String... env) {
            this.label = label;
            this.env = env;
        }

        static TurnipMode current(Context c) {
            String saved = c.getSharedPreferences("panel", Context.MODE_PRIVATE).getString(PREF, SAFE.name());
            try { return valueOf(saved); }
            catch (IllegalArgumentException e) { return SAFE; }
        }

        void save(Context c) {
            c.getSharedPreferences("panel", Context.MODE_PRIVATE).edit().putString(PREF, name()).apply();
        }
    }

    /**
     * Запускает хост и возвращает параметры iKernel для загрузки, которая отрисовывается вместе с ним; нет
     * где отсутствует хост для запуска (пакет, собранный без него, файл `no-gpu` рядом).
     * корневой графический процессор, который библиотека не использует): iOS затем использует ЦП. Драйвер...
     * Сначала проверяется хост, на котором была выполнена последняя загрузка, затем другой, в котором находится пакет с репой.
     * Система часов требует от графического процессора меньше ресурсов, чем система телефона: при этом ни одно устройство водителя не превышает допустимых значений.
     * Пол metal2vulkan, его хост снова опробован под небольшим полом (floor.rs,
     * `small`: Mali-G78 от ARM превосходит его по этому параметру), а затем рисует только для приложений, окно
     * Композитинг сервера на ЦП (`--gpu-not backboardd`; транслятор отклоняет
     * двухплоскостные смеси, с которыми он состоит в композитах).
     */
    static List<String> start(Context c, File home, PhoneDisplay display) {
        String libs = c.getApplicationInfo().nativeLibraryDir;
        File host = new File(libs, HOST);
        if (!host.exists() || new File(home, "no-gpu").exists()) return Collections.emptyList();
        File dir = new File(home, "gpu"), log = new File(home, "gpu-host.log");
        new File(dir, "tmp").mkdirs();
        try {
            Устройство device = Device.current(c);
            File bundleDst = new File(home, "root/System/Library/Extensions/reims-graphics.bundle");
            String bundleAsset = device == Device.WATCH ? WATCH_BUNDLE : device == Device.MAC ? MAC_BUNDLE : BUNDLE;
            if (!installBundle(c, bundleAsset, bundleDst)) {
                boolean hasMacBundle = device == Device.MAC
                        && new File(bundleDst, "Contents/MacOS/reims-graphics").exists();
                if (!hasMacBundle) return Collections.emptyList();
            }
            log.delete();
            логическое значение stuck = false;
            for (int pass = 0; pass < 2 && !stuck; pass++)
            for (boolean turnip : drivers(c, home)) {
                логическое значение small = pass == 1;
                // Кадры передаются в окно этого приложения через ретранслятор, который содержит пакет.
                // хост другого пользователя (загрузчик разработки): для этого пользователя устанавливается соединение.
                // Для отладки рядом с корневым каталогом находится файл gpu-host.args, где каждый аргумент расположен на отдельной строке:
                // Параметры хоста вместо -v (--trace: строка для каждого буфера команд), после
                // водителю, чтобы он мог их изменить.
                List<String> cmd = new ArrayList<>();
                cmd.add(host.getPath());
                cmd.addAll(driver(c, turnip));
                List<String> flags = Kernel.lines(new File(home, "gpu-host.args"));
                if (flags.isEmpty()) cmd.add("-v"); else cmd.addAll(flags);
                // Изображения представляют собой панель гостя (--режим): приложение размещает панель следующим образом
                // их, и личность указывает на то, что гостю было велено нарисовать. Время пребывания часового...
                // Размер корпуса iPhone определяется размером самих часов (PanelView, WatchCase).
                if (device == Device.MAC) {
                    int[] geom = Device.macPanelGeometry(c);
                    Collections.addAll(cmd, "--mode", geom[0] + "x" + geom[1]);
                } else if (display != null) {
                    Collections.addAll(cmd, "--mode", display.mode());
                } else if (device != Device.WATCH) {
                    int[] panel = panel(home);
                    если (панель != null)
                        Collections.addAll(cmd, "--mode", panel[0] + "x" + panel[1]);
                }
                Collections.addAll(cmd, "--display", libs + "/libidroidrelay.so", SOCKET);
                long from = log.length();
                Process p = launch(cmd, dir, log, small);
                // Оно начинает прослушивание, как только получает своё устройство: в тот момент, когда оно появляется.
                if (listens(p, log, from, SOCKET)) {
                    Log.i(TAG, "Главный сервер GPU запущен" + (turnip ? "Turnip" : "драйвер устройства")
                            + (маленький ? ", полный GPU" : "") + ")");
                    remember(c, home, turnip);
                    return options(c, home);
                }
                логическое значение ended = end(p);
                Log.w(TAG, "Главная папка GPU не запустилась с " + (turnip ? "Turnip" : "драйвер устройства"));
                // Тот, который еще не завершился, может по-прежнему удерживать сокет: другие попытки не предпринимаются.
                if (!ended) { stuck = true; break; }
            }
            Log.w(TAG, "no GPU's host (files/gpu-host.log): drawing on the CPU");
        } catch (IOException | InterruptedException e) {
            Log.w(TAG, "no GPU's host: drawing on the CPU", e);
        }
        return Collections.emptyList();
    }

    /** ПРИЛОЖЕНИЯ: только для приложений, оконный сервер выполняет композитинг на ЦП (второй проход команды `start`). */
    enum Probe { YES, APPS, NO_HOST, REFUSED }

    /**
     * Может ли графический процессор этого устройства отображать контент для iOS? Хост запускается при загрузке (без
     * дисплей (подключенный к собственному разъему) и ничего не спрашивал: он слушает, как только библиотека
     * взял устройство. С помощью драйвера устройства, затем с помощью Turnip, где находится пакет.
     * переносит это. Несколько секунд; не в основном потоке.
     */
    static Probe probe(Context c) {
        File host = new File(c.getApplicationInfo().nativeLibraryDir, HOST);
        if (!host.exists()) return Probe.NO_HOST;
        Домашняя директория файла = Kernel.home(c);
        File dir = new File(home, "gpu"), log = new File(home, "gpu-probe.log");
        new File(dir, "tmp").mkdirs();
        log.delete();
        try {
            логическое значение stuck = false;
            for (int pass = 0; pass < 2 && !stuck; pass++)
            for (boolean turnip : drivers(c, null)) {
                List<String> cmd = new ArrayList<>();
                cmd.add(host.getPath());
                cmd.addAll(driver(c, turnip));
                Collections.addAll(cmd, "-v", SOCKET + "-probe");
                long from = log.length();
                Process p = launch(cmd, dir, log, pass == 1);
                boolean up = listens(p, log, from, SOCKET + "-probe");
                логическое значение ended = end(p);
                если (вверху) {
                    remember(c, home, turnip);
                    return pass == 1 ? Probe.APPS : Probe.YES;
                }
                if (!ended) { stuck = true; break; }
            }
            Log.w(TAG, "Хост графического процессора не запустился (files/gpu-probe.log)");
        } catch (IOException | InterruptedException e) {
            Log.w(TAG, "Главная машина GPU не запустилась", e);
        }
        return Probe.REFUSED;
    }

    /**
     * Список драйверов для проверки, в порядке следования: false для собственного драйвера устройства, true для Turnip. Только Turnip.
     * где он находится в упаковке; сначала там, где он был у последнего хоста, принявшего устройство, с
     * этот пакет и эта система (запись `home`, с пометкой: обновление любого из них может изменить
     * Какой драйвер возьмет устройство, сначала собственный драйвер устройства; ни один не указан: драйвер устройства
     *собственный (первый).
     */
    private static List<Boolean> drivers(Context c, File home) {
        boolean carried = carriesTurnip(c);
        логическое значение last = carried && home != null
                && Kernel.lines(new File(home, DRIVER)).equals(java.util.Arrays.asList("turnip", stamp(c)));
        List<Boolean> order = new ArrayList<>();
        order.add(last);
        Если (перенесено) order.add(!last);
        Заказ на возврат;
    }

    статическое логическое значение carriesTurnip(Context c) {
        File libs = new File(c.getApplicationInfo().nativeLibraryDir);
        return new File(libs, TURNIP).exists() && new File(libs, SHIM).exists();
    }

    /**
     * Параметры хоста для драйвера: отсутствуют для собственного драйвера устройства; для Turnip используются параметры --driver и
     * выбранный режим. По умолчанию его буферы несжаты (TU_DEBUG=noubwc). С UBWC,
     * Оба драйвера должны устанавливать TP_UBWC_FLAG_HINT одинаково. В тех случаях, когда они различаются, SurfaceFlinger может отобразить
     * Черные точки в форме ромбов (docs/gpu/adreno-740-turnip.md). gpu-host.args следует за ними.
     * параметры, которые можно переопределить для отладки.
     */
    private static List<String> driver(Context c, boolean turnip) {
        List<String> o = new ArrayList<>();
        if (!turnip) return o;
        for (String env : TurnipMode.current(c).env) Collections.addAll(o, "--env", env);
        Collections.addAll(o, "--driver", c.getApplicationInfo().nativeLibraryDir);
        return o;
    }

    /** Записывает данные о водителе, который принял устройство, с указанием номера этого пакета и этой системы. */
    private static void remember(Context c, File home, boolean turnip) {
        if (home == null) return;
        Строка record = (turnip ? "turnip" : "system") + "
" + stamp(c) + "
";
        try (OutputStream out = new FileFileOutputStream(new File(home, DRIVER))) {
            out.write(record.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "невозможно записать драйвер графического процессора", e);
        }
    }

    /** Установка этого пакета (его последнее обновление) и сборка для этой системы, включая драйверы. */
    private static String stamp(Context c) {
        долго установлен = 0;
        try {
            installed = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            Log.w(TAG, "нет информации о пакете", e);
        }
        return installed + " " + android.os.Build.FINGERPRINT;
    }

    /**
     * Завершает работу хоста, который не принял устройство, и ожидает его, чтобы его сокет освободился для дальнейшего использования.
     * далее: сначала SIGTERM, который завершает работу хоста, не запущенного сразу (gpu-host.cpp,
     * exit_on_sigterm), затем SIGKILL через 3 с, подождали еще 3 с. False там, где процесс не завершился
     * затем (внутри вызова драйвера графического процессора, ожидающего сигнала SIGKILL): его сокет может быть все еще
     * Занято, и вызывающая сторона не пытается использовать другой хост, так что iOS загружается на ЦП без ожидания.
     */
    private static boolean end(Process p) throws InterruptedException {
        p.destroy();
        if (p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) return true;
        p.destroyForcibly();
        return p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** Хост запущен в `dir`, его вывод добавляется в `log`, его кэши (скомпилированные конвейеры) находятся в HOME. */
    private static Process launch(List<String> cmd, File dir, File log, boolean small) throws IOException {
        ProcessBuilder b = new ProcessBuilder(cmd)
                .directory(dir)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log));
        b.environment().put("HOME", dir.getPath());
        if (small) b.environment().put("M2V_SMALL_FLOOR", "1");
        b.environment().put("TMPDIR", new File(dir, "tmp").getPath());
        return b.start();
    }

    /**
     * Прослушивает ли хост сокет в течение 15 секунд после получения устройства и остается ли он в этом состоянии.
     * запущен. Хост, который завершает работу, даже после того, как сообщил о своем прослушивании, или драйвер библиотеки.
     * Отказывается (о чем и говорится, после чего запись завершается), значит нет. `from`: длина лога до хоста.
     * запущен, поэтому учитывается только его собственный результат, каким бы быстрым он ни был.
     */
    private static boolean listens(Process p, File log, long from, String socket)
            throws InterruptedException {
        String ready = "gpu-host: listening on " + socket + "
";
        for (int i = 0; i < 150; i++) {
            // Сначала его строка, затем проверяется, выполняется ли она: хост, который заканчивается после этой строки, — нет.
            boolean said = says(log, from, ready);
            if (!p.isAlive()) return false;
            если (сказано) вернуть true;
            Thread.sleep(100);
        }
        вернуть false;
    }

    /**
     * Панель, которую рисует гость, исходя из идентификатора, записанного при подготовке прошивки.
     * (kernel/identity.cpp), или null, если его нет или используется значение по умолчанию.
     */
    private static int[] panel(File home) {
        int w = 0, h = 0;
        for (String line : Kernel.lines(new File(home, "root/System/Library/Caches/idroid/identity"))) {
            try {
                if (line.startsWith("panel_width=")) w = Integer.parseInt(line.substring(12).trim());
                else if (line.startsWith("panel_height=")) h = Integer.parseInt(line.substring(13).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return w > 0 && h > 0 ? new int[]{w, h} : null;
    }

    /** Собственный лог зонда, достаточно короткий для чтения и вставки с экрана настроек. */
    static String probeDetail(Context c, "Результат зондирования") {
        StringBuilder detail = new StringBuilder();
        // NO_HOST не запустил хост и не заменил журнал, оставленный предыдущей проверкой.
        if (outcome != Probe.NO_HOST) {
            File log = new File(Kernel.home(c), "gpu-probe.log");
            try (RandomAccessFile r = new RandomAccessFile(log, "r")) {
                byte[] b = new byte[(int) Math.min(r.length(), 65536)];
                r.readFully(b);
                for (String line : new String(b, java.nio.charset.StandardCharsets.UTF_8).split("
")) {
                    line = line.trim();
                    если (!line.contains("устройство не соответствует минимальному уровню выполнения: ему не хватает")
                            && !line.contains("Устройство находится ниже минимального уровня среды выполнения: ему не хватает")
                            && !line.startsWith("gpu-host:")) continue;
                    int limit = Math.min(1024, 4096 - detail.length() - (detail.length() > 0 ? 1 : 0));
                    если (limit < 2) break;
                    if (detail.length() > 0) detail.append('
');
                    detail.append(line.length() > limit ? line.substring(0, limit - 1) + "…" : line);
                    if (detail.length() >= 4096) break;
                }
            } catch (IOException e) {
                // Отсутствие или нечитаемость записи в журнале также является обнаруженной проблемой, а не дополнительной проверкой.
            }
        }
        return outcome.name() + "
" + (detail.length() == 0
                ? c.getString(R.string.gpu_detail_missing) : detail.toString());
    }

    /** В этом файле объясняется, что именно скрипт scripts/boot-gpu.sh предоставляет ядру ikernel и почему. */
    private static List<String> options(Context c, File home) {
        List<String> o = new ArrayList<>();
        Collections.addAll(o, "--gpu", SOCKET);
        // CameraCaptured работает только с графическим процессором без поставщика ISP; при наличии такого поставщика используется Metal.
        // Устройство — это то, через что отрисовывается предварительный просмотр, и его исключение приводит к циклическому сбою демона.
        // ('Выходные данные не могут быть равны nil'). Стоимость повторной попытки для отклоненных конвейеров (сотни
        // Создание второго экземпляра (каждый из которых представляет собой полный перевод на стороне хоста) обрабатывается на стороне хоста.
        // где кэши хоста графического процессора отклоняют создание конвейера вместо повторного преобразования.
        File cameraProvider = new File(home, "root/System/Library/MediaCapture/ISP.mediacapture");
        если (!cameraProvider.isFile())
            Collections.addAll(o, "--gpu-not", "cameracaptured");
        if (Device.current(c) != Device.MAC) {
            Collections.addAll(o, "--guest-env", "CA_DISABLE_PRECOMPILED_PIPELINES=1",
                    "--guest-env", "CA_DISABLE_COMPRESSED_CG_IMAGES=1");
        }
        Collections.addAll(o, "--guest-env", "RB_DISABLE_GPU=1",
                "--guest-env", "CA_DISABLE_COMPUTE_BLUR=1",
                "--guest-env", "CA_DISABLE_BACKDROP_COMPUTE=1");
        // iOS отрисовывает изображение так часто, как обновляется этот экран, в пределах возможностей системы.
        // Максимальная заявленная частота обновления может быть выше (режим 165 Гц на панели с ограничением частоты обновления).
        // при 120 Гц): запрос на это приводит к неравномерному повторению и пропуску кадров в SurfaceFlinger.
        // Эта команда, записываемая при загрузке, исправляет ритм гостевой системы для текущей сессии: kernel/main.cpp
        // Переносит значение из параметра --refresh в среду гостевой системы один раз, и ничто не сможет его изменить.
        // Изменить это без перезагрузки. Скорость загрузки игнорирует режим энергосбережения: ограничение скорости.
        // При частоте 60 Гц в режиме сохранения гостевая система будет оставаться в этом режиме на протяжении всей сессии.
        // PanelView ограничивает частоту запросов только для своего окна и слоев до 60 Гц во время сохранения
        // включено и позволяет им вернуться к тарифу гостя, когда скидка отключается.
        // Если включен режим экономии, гость может перемещаться над панелью с частотой 60 Гц до тех пор, пока режим экономии не выключится.
        float allowed = allowedRate(c, false);
        if (allowed >= 10) Collections.addAll(o, "--refresh", String.valueOf(Math.round(allowed)));
        return o;
    }

    /**
     * Частота обновления экрана по умолчанию: самый высокий текущий режим.
     * разрешение на уровне или ниже пикового значения, допускаемого системой («saver»: ограничено 60 Гц,
     * в каком режиме энергосбережения панель остается включенной. 0 без отображения.
     * `peak_refresh_rate` — это системная настройка для каждого пользователя, предназначенная для данного приложения.
     * и если не установлено, то известного ограничения нет.
     */
    static float allowedRate(Context c, boolean saver) {
        float allowed = 0;
        Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        если (d == null) вернуть 0;
        float peak = Settings.System.getFloat(c.getContentResolver(), "peak_refresh_rate", 0);
        if (saver) peak = Math.min(peak == 0 ? 60 : peak, 60);
        float active = d.getMode().getRefreshRate();
        // Ограничение неизвестно (настройка отсутствует): используйте самый быстрый режим при этом разрешении, так как
        // ранее. Имея крышку, но без посадочного места под ней, закрепите зажим на крышке.
        for (Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == d.getMode().getPhysicalWidth()
                    && m.getPhysicalHeight() == d.getMode().getPhysicalHeight()
                    && (peak == 0 || m.getRefreshRate() <= peak + 1))
                allowed = Math.max(allowed, m.getRefreshRate());
        if (allowed == 0) allowed = peak == 0 ? active : Math.min(active, peak);
        Возврат разрешен;
    }

    /** Файлы пакета (те, что находятся в папке `from`) преобразуются в папку `to`, если они различаются; значение false, если в пакете нет файлов. */
    private static boolean installBundle(Context c, String from, File to) throws IOException {
        логическое значение any = false;
        try (ZipFile apk = new ZipFile(c.getApplicationInfo().sourceDir)) {
            for (Enumeration<? extends ZipEntry> all = apk.entries(); all.hasMoreElements(); ) {
                ZipEntry e = all.nextElement();
                if (e.isDirectory() || !e.getName().startsWith(from)) continue;
                any = true;
                File f = new File(to, e.getName().substring(from.length()));
                if (!f.getCanonicalPath().startsWith(to.getCanonicalPath() + File.separator)) continue;
                f.getParentFile().mkdirs();
                try (InputStream in = apk.getInputStream(e)) {
                    byte[] bytes = readAll(in);
                    if (f.exists() && f.length() == bytes.length && java.util.Arrays.equals(bytes, readAll(f))) continue;
                    // Новый файл, а не старый, перезаписанный: процесс, который его отобразил, сохраняет свой собственный.
                    File fresh = new File(f.getPath() + ".new");
                    try (OutputStream out = new FileFileOutputStream(fresh)) {
                        out.write(bytes);
                    }
                    if (!fresh.renameTo(f)) throw new IOException("Невозможно вставить " + f + " на место");
                }
            }
        }
        вернуть любой;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0; ) all.write(buf, 0, n);
        return all.toByteArray();
    }

    private static byte[] readAll(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) {
            return readAll(in);
        }
    }

    /** Определяет, что именно показывает `log`, начиная с байта `from` и далее (первые 64 КиБ этого байта). */
    private static boolean says(File log, long from, String what) {
        try (RandomAccessFile r = new RandomAccessFile(log, "r")) {
            r.seek(Math.min(from, r.length()));
            byte[] b = new byte[(int) Math.min(r.length() - r.getFilePointer(), 65536)];
            r.readFully(b);
            return new String(b, java.nio.charset.StandardCharsets.ISO_8859_1).contains(what);
        } catch (IOException e) {
            вернуть false;
        }
    }
                }
