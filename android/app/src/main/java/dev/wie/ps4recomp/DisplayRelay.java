package dev.wie.ps4recomp;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Choreographer;
import android.view.Surface;
import java.nio.*;
import java.util.concurrent.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/**
 * Optional presentation stage for runtimes without a native presentation limit.
 * Drain the producer independently of the display clock. No CPU pixel copies.
 * All GL resources and VSYNC callbacks belong to one thread.
 */
final class DisplayRelay implements Choreographer.FrameCallback, AutoCloseable {
    private final HandlerThread thread = new HandlerThread("DisplayRelay");
    private final Handler worker;
    private final DisplayPacing pacing;
    private EGLDisplay display = EGL_NO_DISPLAY;
    private EGLSurface window = EGL_NO_SURFACE;
    private EGLContext context = EGL_NO_CONTEXT;
    private Choreographer clock;
    private SurfaceTexture stream;
    private Surface input;
    private final float[] matrix = new float[16];
    private final FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
            .asFloatBuffer().put(new float[]{-1,-1, 1,-1, -1,1, 1,1});
    private int transform, count;
    private long since;
    private boolean queued;
    private volatile boolean closed;
    private volatile String sample = "采样中";
    private volatile long timestamp;

    private DisplayRelay(int rate) {
        pacing = new DisplayPacing(rate);
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    static DisplayRelay open(Surface target, int width, int height, int rate) {
        DisplayRelay relay = new DisplayRelay(rate);
        FutureTask<Void> task = new FutureTask<>(() -> {
            relay.init(target,width,height);
            return null;
        });
        relay.worker.post(task);
        try {
            task.get(1000,TimeUnit.MILLISECONDS);
            return relay;
        } catch (Exception failure) {
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            android.util.Log.w("DisplayRelay","Using direct presentation",failure);
            relay.close();
            return null;
        }
    }

    Surface input() { return input; }

    String sample() {
        if (timestamp != 0 && System.nanoTime()-timestamp > 3_000_000_000L) return "暂无采样";
        return sample;
    }

    void resize(int width, int height) {
        worker.post(() -> {
            if (!closed) stream.setDefaultBufferSize(width,height);
        });
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("Display relay initialization failed");
    }

    private static int compile(int type, String code) {
        int shader = glCreateShader(type);
        glShaderSource(shader,code);
        glCompileShader(shader);
        int[] status = new int[1];
        glGetShaderiv(shader,GL_COMPILE_STATUS,status,0);
        require(status[0] != 0);
        return shader;
    }

    private void init(Surface target, int w, int h) {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        require(eglInitialize(display,null,0,null,0));
        EGLConfig[] configs = new EGLConfig[1];
        require(eglChooseConfig(display,new int[]{EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,
                EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                EGL_NONE},0,configs,0,1,new int[1],0) && configs[0]!=null);
        context = eglCreateContext(display,configs[0],EGL_NO_CONTEXT,
                new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        require(context != EGL_NO_CONTEXT);
        window = eglCreateWindowSurface(display,configs[0],target,new int[]{EGL_NONE},0);
        require(window != EGL_NO_SURFACE && eglMakeCurrent(display,window,window,context));
        int program = glCreateProgram();
        glAttachShader(program,compile(GL_VERTEX_SHADER,
                "attribute vec2 p; uniform mat4 m; varying vec2 uv; void main(){"+
                "gl_Position=vec4(p,0.,1.); uv=(m*vec4(p*.5+.5,0.,1.)).xy;}"));
        glAttachShader(program,compile(GL_FRAGMENT_SHADER,
                "#extension GL_OES_EGL_image_external : require\nprecision highp float;"+
                "uniform samplerExternalOES s; varying vec2 uv; void main(){"+
                "gl_FragColor=vec4(texture2D(s,uv).rgb,1.);}"));
        glLinkProgram(program);
        int[] result = new int[1];
        glGetProgramiv(program,GL_LINK_STATUS,result,0);
        require(result[0]!=0);
        glUseProgram(program);
        transform = glGetUniformLocation(program,"m");
        int position = glGetAttribLocation(program,"p");
        quad.flip();
        glVertexAttribPointer(position,2,GL_FLOAT,false,0,quad);
        glEnableVertexAttribArray(position);
        glGenTextures(1,result,0);
        int external = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
        glBindTexture(external,result[0]);
        glTexParameteri(external,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(external,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        require(glGetError()==GL_NO_ERROR);
        clock = Choreographer.getInstance();
        stream = new SurfaceTexture(result[0]);
        stream.setDefaultBufferSize(w,h);
        stream.setOnFrameAvailableListener(texture -> {
            if (closed) return;
            try {
                texture.updateTexImage();
            } catch (RuntimeException lost) {
                if (!closed) android.util.Log.w("DisplayRelay","Frame unavailable",lost);
                return;
            }
            if (!queued) {
                queued = true;
                clock.postFrameCallback(this);
            }
        },worker);
        input = new Surface(stream);
    }

    private final int[] size = new int[2];
    @Override public void doFrame(long now) {
        if (closed) return;
        if (!pacing.due(now)) {
            clock.postFrameCallback(this);
            return;
        }
        queued = false;
        if (!eglQuerySurface(display,window,EGL_WIDTH,size,0) ||
                !eglQuerySurface(display,window,EGL_HEIGHT,size,1)) return;
        glViewport(0,0,size[0],size[1]);
        stream.getTransformMatrix(matrix);
        glUniformMatrix4fv(transform,1,false,matrix,0);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
        if (!eglSwapBuffers(display,window)) return;
        long end = System.nanoTime();
        if (since == 0 || end-since > 3_000_000_000L) {
            since = end;
            count = 0;
            return;
        }
        count++;
        if (end-since >= 1_000_000_000L) {
            sample = String.format(java.util.Locale.ROOT,"%.1f FPS",count*1e9/(end-since));
            timestamp = since = end;
            count = 0;
        }
    }

    @Override public void close() {
        closed = true;
        worker.post(() -> {
            if (clock != null) clock.removeFrameCallback(this);
            if (input != null) input.release();
            if (stream != null) stream.release();
            if (display != EGL_NO_DISPLAY) {
                eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
                if (window != EGL_NO_SURFACE) eglDestroySurface(display,window);
                if (context != EGL_NO_CONTEXT) eglDestroyContext(display,context);
                eglTerminate(display);
            }
            eglReleaseThread();
            thread.quit();
        });
    }
}
