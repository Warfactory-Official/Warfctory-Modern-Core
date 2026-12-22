package co.warfactory.window;

import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.ImmediateWindowHandler;
import net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper;
import net.neoforged.neoforgespi.earlywindow.ImmediateWindowProvider;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.Platform;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Game window from JVM start until the first loading overlay. A thread draws until {@link #setupMinecraftWindow}, then
 * {@link #periodicTick} on the main thread.
 */
public final class WfWindow implements ImmediateWindowProvider {
    static final Logger LOGGER = LoggerFactory.getLogger("WF2 window");
    private static final String NAME = "wf2window";
    private static final int[][] GL_VERSIONS = {{4, 6}, {4, 5}, {4, 3}, {4, 1}, {3, 3}, {3, 2}};
    private static final long FRAME_MS = 25;

    /** {@code fml.toml} of existing installs names the default provider. */
    public static final class Select implements GraphicsBootstrapper {
        @Override
        public String name() {
            return NAME;
        }

        @Override
        public void bootstrap(String[] arguments) {
            FMLConfig.updateConfig(FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER, NAME);
        }
    }

    private final int[] a = new int[1];
    private final int[] b = new int[1];
    private long window;
    private String glVersion;
    private Thread painter;
    private final CountDownLatch drawn = new CountDownLatch(1);
    private volatile boolean handedOff;
    private volatile int fbWidth;
    private volatile int fbHeight;
    private Splash splash;
    private long lastFrame;
    private Method overlay;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Runnable initialize(String[] arguments) {
        int width = Integer.parseInt(argument(arguments, "--width", FMLConfig.getIntConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_WIDTH) + ""));
        int height = Integer.parseInt(argument(arguments, "--height", FMLConfig.getIntConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_HEIGHT) + ""));
        open(width, height, "Minecraft* " + argument(arguments, "--fml.mcVersion", ""));
        painter = new Thread(this::paint, "WF2 window");
        painter.setDaemon(true);
        painter.start();
        // shown with a picture in it
        try {
            drawn.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        GLFW.glfwShowWindow(window);
        GLFW.glfwPollEvents();
        GLFW.glfwGetError(null);
        return this::periodicTick;
    }

    private static String argument(String[] arguments, String name, String missing) {
        for (int i = 0; i + 1 < arguments.length; i++) {
            if (arguments[i].equals(name)) {
                return arguments[i + 1];
            }
        }
        return missing;
    }

    private void open(int width, int height, String windowClass) {
        if (!GLFW.glfwInit()) {
            crash("GLFW failed to start.");
        }
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
        // vanilla's class; window rules match on it
        GLFW.glfwWindowHintString(GLFW.GLFW_X11_CLASS_NAME, windowClass);
        GLFW.glfwWindowHintString(GLFW.GLFW_X11_INSTANCE_NAME, windowClass);
        var skipped = FMLConfig.<String>getListConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_SKIP_GL_VERSIONS);
        for (int[] version : GL_VERSIONS) {
            if (skipped.contains(version[0] + "." + version[1])) {
                continue;
            }
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, version[0]);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, version[1]);
            window = GLFW.glfwCreateWindow(width, height, "Warfactory 2", 0, 0);
            if (window != 0) {
                break;
            }
        }
        // vanilla throws on an error left pending
        GLFW.glfwGetError(null);
        if (window == 0) {
            crash("No OpenGL 3.2 or newer. Update the graphics driver.");
        }
        glVersion = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_CONTEXT_VERSION_MAJOR) + "."
                + GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_CONTEXT_VERSION_MINOR);
        if (FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_MAXIMIZED)) {
            GLFW.glfwMaximizeWindow(window);
        } else {
            long monitor = GLFW.glfwGetPrimaryMonitor();
            GLFWVidMode mode = monitor == 0 ? null : GLFW.glfwGetVideoMode(monitor);
            if (mode != null) {
                GLFW.glfwGetMonitorPos(monitor, a, b);
                GLFW.glfwSetWindowPos(window, a[0] + (mode.width() - width) / 2, b[0] + (mode.height() - height) / 2);
            }
        }
        GLFW.glfwSetWindowCloseCallback(window, w -> LOGGER.warn("Close requested from outside the game"));
        GLFW.glfwSetFramebufferSizeCallback(window, (w, x, y) -> resized(x, y));
        measure();
    }

    private void measure() {
        int[] w = new int[1];
        int[] h = new int[1];
        GLFW.glfwGetFramebufferSize(window, w, h);
        resized(w[0], h[0]);
    }

    /** 0 = minimised. */
    private void resized(int width, int height) {
        if (width > 0 && height > 0) {
            fbWidth = width;
            fbHeight = height;
        }
    }

    private void paint() {
        GLFW.glfwMakeContextCurrent(window);
        try {
            GLFW.glfwSwapInterval(0);
            GL.createCapabilities();
            splash = new Splash();
            while (!handedOff) {
                // Main thread goes seconds without polling => size callbacks late. macOS: main thread only.
                if (Platform.get() != Platform.MACOSX) {
                    measure();
                }
                splash.draw(fbWidth, fbHeight);
                GLFW.glfwSwapBuffers(window);
                drawn.countDown();
                Thread.sleep(FRAME_MS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | java.io.IOException e) {
            LOGGER.error("Loading picture failed; the window stays blank", e);
            splash = null;
        } finally {
            GL.setCapabilities(null);
            GLFW.glfwMakeContextCurrent(0);
        }
    }

    @Override
    public long setupMinecraftWindow(IntSupplier width, IntSupplier height, Supplier<String> title, LongSupplier monitor) {
        ImmediateWindowHandler.updateProgress("Starting graphics");
        handedOff = true;
        try {
            painter.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        GLFW.glfwSetWindowTitle(window, title.get());
        GLFW.glfwSetFramebufferSizeCallback(window, null).free();
        measure();
        return window;
    }

    @Override
    public boolean positionWindow(Optional<Object> monitor, IntConsumer width, IntConsumer height, IntConsumer x, IntConsumer y) {
        GLFW.glfwGetWindowSize(window, a, b);
        width.accept(a[0]);
        height.accept(b[0]);
        GLFW.glfwGetWindowPos(window, a, b);
        x.accept(a[0]);
        y.accept(b[0]);
        // Wayland: position unavailable
        GLFW.glfwGetError(null);
        return true;
    }

    @Override
    public void updateFramebufferSize(IntConsumer width, IntConsumer height) {
        measure();
        width.accept(fbWidth);
        height.accept(fbHeight);
    }

    @Override
    public void periodicTick() {
        GLFW.glfwPollEvents();
        long now = System.nanoTime();
        if (!handedOff || splash == null || now - lastFrame < FRAME_MS * 1_000_000) {
            return;
        }
        lastFrame = now;
        measure();
        splash.drawInGame(fbWidth, fbHeight);
        GLFW.glfwSwapBuffers(window);
    }

    @Override
    public void updateModuleReads(ModuleLayer layer) {
        Module neoforge = layer.findModule("neoforge").orElseThrow();
        getClass().getModule().addReads(neoforge);
        for (Method method : Class.forName(neoforge, "net.neoforged.neoforge.client.loading.NoVizFallback").getMethods()) {
            if (method.getName().equals("loadingOverlay")) {
                overlay = method;
            }
        }
    }

    /** Vanilla's overlay; wfcore draws it through the two properties. JDK types: no shared classes across the layers. */
    @Override
    @SuppressWarnings("unchecked")
    public <T> Supplier<T> loadingOverlay(Supplier<?> mc, Supplier<?> reload, Consumer<Optional<Throwable>> done, boolean fade) {
        if (splash != null) {
            Splash picture = splash;
            Consumer<float[]> draw = a -> picture.drawOverlay((int) a[0], (int) a[1], a[2], a[3]);
            Runnable close = picture::close;
            System.getProperties().put("wf2.window.draw", draw);
            System.getProperties().put("wf2.window.close", close);
        }
        try {
            return (Supplier<T>) overlay.invoke(null, mc, reload, done, fade);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String getGLVersion() {
        return glVersion;
    }

    @Override
    public void crash(String message) {
        LOGGER.error("{}", message);
        TinyFileDialogs.tinyfd_messageBox("Warfactory 2", message.replace('"', ' ').replace('\'', ' '), "ok", "error", true);
        System.exit(1);
    }
}
