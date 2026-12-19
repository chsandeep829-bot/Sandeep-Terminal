package com.sandeep.terminal;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private LinearLayout root, transcript;
    private ScrollView scroll;
    private EditText input;
    private TextView status;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private File currentDir;
    private boolean linuxMode = false;
    private String linuxCwd = "/root";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("terminal", MODE_PRIVATE);
        try { if (!Python.isStarted()) Python.start(new AndroidPlatform(this)); }
        catch (Exception e) { android.util.Log.e("SandeepTerminal", "Python startup failed", e); }
        currentDir = getExternalFilesDir(null);
        if (currentDir == null) currentDir = getFilesDir();
        buildUi();
        print("Sandeep Terminal 1.2.0\nAndroid app shell • type 'help' for commands.\n");
        prompt();
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(10, 15, 22));
        root.setPadding(12, 10, 12, 10);
        setContentView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = new TextView(this);
        heading.setText("SANDEEP TERMINAL");
        heading.setTextColor(Color.rgb(100, 220, 170));
        heading.setTextSize(16);
        heading.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        Button settings = new Button(this);
        settings.setText("Settings");
        settings.setOnClickListener(v -> showSettings());
        top.addView(settings);
        root.addView(top);

        scroll = new ScrollView(this);
        transcript = new LinearLayout(this);
        transcript.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(transcript);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(11);
        root.addView(status);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setHint("Enter command…");
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(14);
        input.setSelectAllOnFocus(false);
        bottom.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button run = new Button(this);
        run.setText("Run");
        run.setOnClickListener(v -> submit());
        bottom.addView(run);
        root.addView(bottom);
        input.setOnEditorActionListener((v, action, event) -> { submit(); return true; });
    }

    private void print(String value) {
        TextView line = new TextView(this);
        line.setText(value);
        line.setTextColor(Color.rgb(218, 228, 235));
        line.setTextSize(13);
        line.setTypeface(Typeface.MONOSPACE);
        line.setTextIsSelectable(true);
        transcript.addView(line);
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private void prompt() {
        if (linuxMode) status.setText("Debian " + linuxCwd + "  |  PRoot (no Android root)");
        else status.setText(currentDir.getAbsolutePath() + "  |  Android UID (no root)");
    }

    private void submit() {
        String command = input.getText().toString().trim();
        if (command.isEmpty()) return;
        input.setText("");
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(input.getWindowToken(), 0);
        print("\n$ " + command);
        if (command.equals("clear")) {
            transcript.removeAllViews();
            prompt();
            return;
        }
        if (command.equals("help")) {
            print("Commands:\n  help              Show this help\n  clear             Clear terminal\n  pwd / cd          Directory shortcuts\n  linux install     Download and install Debian Bookworm\n  linux status      Show Linux engine status\n  linux start       Run subsequent commands in Debian\n  linux stop        Return to Android shell\n  linux run CMD     Run one command in Debian\n  ai PROMPT         Ask configured Ollama model\n  python            Open embedded Python console (Android mode)\n  python file.py    Run embedded Python script\n  pip list          List bundled Python packages\n  settings          Configure Ollama connection\n\nLinux uses PRoot without Android root. Debian packages are installed with apt inside Linux mode. Embedded Python 3.13 remains available in Android mode.");
            return;
        }
        if (command.equals("settings")) { showSettings(); return; }
        if (command.equals("linux") || command.equals("linux status")) {
            print("Debian: " + (LinuxEnvironment.isInstalled(this) ? "installed" : "not installed")
                    + "\nPRoot engine: " + (LinuxEnvironment.isEngineAvailable(this) ? "available" : "missing")
                    + "\nMode: " + (linuxMode ? "Linux" : "Android")
                    + "\nUse linux install, then linux start.");
            return;
        }
        if (command.equals("linux install")) { installLinux(); return; }
        if (command.equals("linux start")) {
            if (!LinuxEnvironment.isInstalled(this)) { print("Debian is not installed. Run: linux install"); return; }
            if (!LinuxEnvironment.isEngineAvailable(this)) { print("PRoot engine is missing from this APK. Install the latest successful GitHub Actions build."); return; }
            linuxMode = true; linuxCwd = "/root";
            print("Debian mode enabled. Commands now run inside Debian. Type linux stop to return to Android shell.");
            prompt(); return;
        }
        if (command.equals("linux stop")) {
            linuxMode = false;
            print("Returned to Android shell.");
            prompt(); return;
        }
        if (command.startsWith("linux run ")) {
            runLinuxCommand(command.substring(10).trim(), "/root");
            return;
        }
        if (linuxMode) {
            if (command.startsWith("ai ")) { askOllama(command.substring(3).trim()); return; }
            if (command.equals("pwd")) { print(linuxCwd); return; }
            if (command.equals("cd") || command.startsWith("cd ")) {
                String target = command.length() > 2 ? command.substring(2).trim() : "/root";
                linuxCwd = resolveLinuxPath(target, linuxCwd);
                print(linuxCwd);
                return;
            }
            runLinuxCommand(command, linuxCwd);
            return;
        }
        if (command.equals("pwd")) { print(currentDir.getAbsolutePath()); return; }
        if (command.equals("cd") || command.startsWith("cd ")) {
            String target = command.length() > 2 ? command.substring(2).trim() : "";
            if (target.isEmpty() || target.equals("~")) currentDir = getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir();
            else {
                File next = new File(target.startsWith("/") ? target : currentDir.getAbsolutePath() + "/" + target);
                try { next = next.getCanonicalFile(); } catch (Exception ignored) {}
                if (next.isDirectory()) currentDir = next; else print("cd: directory not found: " + target);
            }
            prompt(); return;
        }
        if (command.equals("python") || command.equals("python3")) {
            showPythonConsole();
            return;
        }
        if (command.startsWith("python ") || command.startsWith("python3 ")) {
            String args = command.substring(command.indexOf(' ') + 1).trim();
            runPythonCommand(args);
            return;
        }
        if (command.equals("pip") || command.equals("pip list")) {
            runPythonHelper("package_list");
            return;
        }
        if (command.startsWith("pip show ")) {
            runPythonHelper("package_info", command.substring(9).trim());
            return;
        }
        if (command.startsWith("pip install ")) {
            print("Runtime pip installation is not enabled. Add an Android-compatible package in app/build.gradle and rebuild the APK.");
            return;
        }
        if (command.equals("pip --version")) {
            print("Use pip list or pip show NAME to inspect bundled Python packages.");
            return;
        }
        if (command.startsWith("ai ")) {
            askOllama(command.substring(3).trim());
            return;
        }
        runShell(command);
    }

    private void runPythonCommand(String args) {
        if (args.equals("--version") || args.equals("-V")) { runPythonHelper("version"); return; }
        if (args.startsWith("-c ")) {
            String code = args.substring(3).trim();
            if ((code.startsWith("\"") && code.endsWith("\"")) || (code.startsWith("'") && code.endsWith("'"))) code = code.substring(1, code.length() - 1);
            executePython(code);
            return;
        }
        File script = new File(args);
        if (!script.isAbsolute()) script = new File(currentDir, args);
        if (!script.isFile()) { print("python: file not found: " + args); return; }
        try {
            try (FileInputStream in = new FileInputStream(script);
                 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192];
                int count;
                while ((count = in.read(chunk)) != -1) buffer.write(chunk, 0, count);
                executePython(buffer.toString("UTF-8"));
            }
        } catch (Exception e) { print("Python file error: " + e.getMessage()); }
    }

    private void executePython(String code) {
        worker.execute(() -> {
            String result;
            try {
                if (!Python.isStarted()) Python.start(new AndroidPlatform(this));
                PyObject runtime = Python.getInstance().getModule("terminal_runtime");
                result = runtime.callAttr("run_code", code, currentDir.getAbsolutePath()).toString();
                if (result.isEmpty()) result = "(Python completed with no output)";
            } catch (Exception e) { result = "Python error: " + e.getMessage(); }
            final String output = result;
            runOnUiThread(() -> { print(output); prompt(); });
        });
    }

    private void runPythonHelper(String method, String argument) {
        worker.execute(() -> {
            String result;
            try {
                if (!Python.isStarted()) Python.start(new AndroidPlatform(this));
                PyObject runtime = Python.getInstance().getModule("terminal_runtime");
                result = (argument == null) ? runtime.callAttr(method).toString()
                        : runtime.callAttr(method, argument).toString();
            } catch (Exception e) { result = "Python error: " + e.getMessage(); }
            final String output = result;
            runOnUiThread(() -> { print(output); prompt(); });
        });
    }

    private void runPythonHelper(String method) { runPythonHelper(method, null); }

    private void showPythonConsole() {
        EditText editor = new EditText(this);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setMinLines(8);
        editor.setSingleLine(false);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setHint("print('Hello from Python 3.13')");
        new AlertDialog.Builder(this).setTitle("Python console")
                .setView(editor)
                .setNegativeButton("Close", null)
                .setPositiveButton("Run", (dialog, which) -> executePython(editor.getText().toString()))
                .show();
    }

    private void installLinux() {
        if (LinuxEnvironment.isInstalled(this)) { print("Debian is already installed."); return; }
        status.setText("Installing Debian…");
        print("Starting Debian installation. Keep the app open and allow several minutes; the root filesystem needs several hundred MB of free storage.");
        worker.execute(() -> {
            String result;
            try {
                LinuxEnvironment.install(this, message -> runOnUiThread(() -> { status.setText(message); print("[Linux] " + message); }));
                result = "Debian installation completed. Run linux start, then apt update.";
            } catch (Exception e) { result = "Debian installation failed: " + e.getMessage(); }
            final String output = result;
            runOnUiThread(() -> { print(output); prompt(); });
        });
    }

    private String resolveLinuxPath(String target, String base) {
        if (target.isEmpty() || target.equals("~")) target = "/root";
        else if (target.startsWith("~/")) target = "/root/" + target.substring(2);
        else if (!target.startsWith("/")) target = base + "/" + target;
        java.util.ArrayDeque<String> parts = new java.util.ArrayDeque<>();
        for (String part : target.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) { if (!parts.isEmpty()) parts.removeLast(); }
            else parts.addLast(part);
        }
        StringBuilder path = new StringBuilder("/");
        for (String part : parts) { if (path.length() > 1) path.append("/"); path.append(part); }
        return path.toString();
    }

    private void runLinuxCommand(String command, String workingDirectory) {
        if (!LinuxEnvironment.isInstalled(this)) { print("Debian is not installed. Run: linux install"); return; }
        status.setText("Running in Debian…");
        worker.execute(() -> {
            StringBuilder out = new StringBuilder();
            try {
                Process process = LinuxEnvironment.startCommand(this, command, workingDirectory);
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) out.append(line).append("\n");
                }
                int code = process.waitFor();
                out.append("[exit ").append(code).append("]");
            } catch (Exception e) { out.append("Linux error: ").append(e.getMessage()); }
            final String result = out.toString();
            runOnUiThread(() -> { if (!result.isEmpty()) print(result); prompt(); });
        });
    }

    private void runShell(String command) {
        if (linuxMode) { runLinuxCommand(command, linuxCwd); return; }
        status.setText("Running…");
        worker.execute(() -> {
            StringBuilder out = new StringBuilder();
            try {
                Process process = new ProcessBuilder("/system/bin/sh", "-c", command)
                        .directory(currentDir).redirectErrorStream(true).start();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) out.append(line).append('\n');
                }
                int code = process.waitFor();
                out.append("[exit ").append(code).append("]");
            } catch (Exception e) { out.append("Error: ").append(e.getMessage()); }
            final String result = out.toString();
            runOnUiThread(() -> { if (!result.isEmpty()) print(result); prompt(); });
        });
    }

    private void askOllama(String promptText) {
        if (promptText.isEmpty()) { print("Usage: ai your question"); return; }
        String endpoint = prefs.getString("endpoint", "http://127.0.0.1:11434");
        String model = prefs.getString("model", "qwen3:0.6b");
        status.setText("Contacting Ollama…");
        worker.execute(() -> {
            String answer;
            HttpURLConnection connection = null;
            try {
                URL url = new URL(endpoint.replaceAll("/+$", "") + "/api/chat");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(120000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                JSONObject body = new JSONObject();
                body.put("model", model);
                body.put("stream", false);
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "user").put("content", promptText));
                body.put("messages", messages);
                try (OutputStream os = connection.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = connection.getResponseCode();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                if (code >= 200 && code < 300) {
                    answer = new JSONObject(response.toString()).getJSONObject("message").optString("content", "(empty response)");
                } else answer = "Ollama HTTP " + code + ": " + response;
            } catch (Exception e) {
                answer = "Ollama connection failed: " + e.getMessage()
                        + "\nCheck the server URL, model name, network access, and that Ollama is running.";
            } finally { if (connection != null) connection.disconnect(); }
            final String result = answer;
            runOnUiThread(() -> { print(result); prompt(); });
        });
    }

    private void showSettings() {
        LinearLayout form = new LinearLayout(this);
        form.setPadding(24, 8, 24, 0);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText endpoint = new EditText(this);
        endpoint.setSingleLine(true);
        endpoint.setHint("http://192.168.1.10:11434");
        endpoint.setText(prefs.getString("endpoint", "http://127.0.0.1:11434"));
        form.addView(endpoint);
        EditText model = new EditText(this);
        model.setSingleLine(true);
        model.setHint("qwen3:0.6b");
        model.setText(prefs.getString("model", "qwen3:0.6b"));
        form.addView(model);
        new AlertDialog.Builder(this).setTitle("Ollama settings")
                .setMessage("Server URL (reachable from this phone) and model name")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString("endpoint", endpoint.getText().toString().trim())
                            .putString("model", model.getText().toString().trim()).apply();
                    print("Ollama settings saved.");
                }).show();
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
