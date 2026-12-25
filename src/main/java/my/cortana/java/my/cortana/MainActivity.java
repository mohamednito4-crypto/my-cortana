package my.cortana;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.Scanner;

public class MainActivity extends Activity {
    static final int PURPLE = Color.rgb(106, 0, 255);
    TextView answer;
    EditText input;
    Button google;
    TextToSpeech tts;
    String question = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(20), dp(20), dp(20), dp(12));

        TextView menu = text("≡", 30, Color.WHITE);
        menu.setGravity(Gravity.END);
        menu.setOnClickListener(v -> askKey());
        root.addView(menu);

        View ring = new View(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(dp(14), PURPLE);
        ring.setBackground(circle);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(90), dp(90));
        size.gravity = Gravity.CENTER_HORIZONTAL;
        size.setMargins(0, 0, 0, dp(24));
        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER);
        middle.addView(ring, size);

        answer = text("Ask me", 22, Color.rgb(150, 90, 255));
        answer.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView scroll = new ScrollView(this);
        middle.addView(answer);
        scroll.setFillViewport(true);
        scroll.addView(middle);
        ring.setOnClickListener(v -> listen());
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        google = new Button(this);
        google.setText("Search Google");
        google.setVisibility(View.GONE);
        google.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=" + Uri.encode(question)))));
        root.addView(google);

        LinearLayout bar = new LinearLayout(this);
        input = new EditText(this);
        input.setHint("ask me anything");
        input.setSingleLine(true);
        input.setTextColor(Color.BLACK);
        input.setHintTextColor(Color.GRAY);
        input.setBackgroundColor(Color.WHITE);
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, id, e) -> { ask(input.getText().toString()); return true; });
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button mic = new Button(this);
        mic.setText("🎤");
        mic.setOnClickListener(v -> listen());
        bar.addView(mic, new LinearLayout.LayoutParams(dp(64), -2));
        root.addView(bar);
        setContentView(root);

        tts = new TextToSpeech(this, status -> {});
        if (key().isEmpty()) askKey();
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    String key() { return getPreferences(MODE_PRIVATE).getString("key", ""); }

    void askKey() {
        EditText box = new EditText(this);
        box.setText(key());
        new AlertDialog.Builder(this).setTitle("Enter your Gemini API key").setView(box)
            .setPositiveButton("Save", (d, w) -> getPreferences(MODE_PRIVATE).edit()
                .putString("key", box.getText().toString().trim()).apply())
            .show();
    }

    void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        try { startActivityForResult(i, 1); }
        catch (ActivityNotFoundException e) { answer.setText("Voice input isn’t available on this phone."); }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 1 && result == RESULT_OK && data != null)
            ask(data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).get(0));
    }

    void ask(String q) {
        if (q.trim().isEmpty()) return;
        question = q;
        input.setText("");
        google.setVisibility(View.VISIBLE);
        answer.setText("Thinking…");
        String apiKey = key();
        new Thread(() -> {
            String reply;
            try {
                URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("x-goog-api-key", apiKey);
                c.setDoOutput(true);
                String prompt = "Answer briefly, in plain text, in the language of the question: " + q;
                JSONObject body = new JSONObject().put("contents", new JSONArray().put(
                    new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes("UTF-8")); }
                if (c.getResponseCode() != 200) reply = "Error " + c.getResponseCode() + ". Check your key or try later.";
                else try (Scanner s = new Scanner(c.getInputStream(), "UTF-8").useDelimiter("\\A")) {
                    reply = new JSONObject(s.next()).getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                }
            } catch (Exception e) {
                reply = "I couldn’t get an answer. Check your internet.";
            }
            String done = reply;
            runOnUiThread(() -> {
                answer.setText(done);
                tts.speak(done, TextToSpeech.QUEUE_FLUSH, null, "a");
            });
        }).start();
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }
}
