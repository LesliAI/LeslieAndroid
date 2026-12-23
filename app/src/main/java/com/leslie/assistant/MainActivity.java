package com.leslie.assistant;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    LinearLayout root, messages;
    EditText input;
    TextView status;
    TextToSpeech tts;
    SharedPreferences prefs;
    ExecutorService worker = Executors.newSingleThreadExecutor();
    boolean voiceMode = false;

    final int BG = Color.rgb(16,19,38);
    final int PANEL = Color.rgb(31,35,62);
    final int PURPLE = Color.rgb(153,120,255);

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("leslie_memory", MODE_PRIVATE);
        tts = new TextToSpeech(this, r -> {
            if (r == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("ru", "RU"));
        });
        buildChat();
        restoreHistory();
    }

    TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    android.graphics.drawable.GradientDrawable shape(int color) {
        android.graphics.drawable.GradientDrawable d =
            new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(35);
        return d;
    }

    void buildChat() {
        root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(16,16,16,12);
        root.setBackgroundColor(BG);
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = label("✦  Лесли",25,Color.WHITE);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView voice = label("Голос",16,Color.WHITE);
        voice.setPadding(15,12,15,12);
        voice.setBackground(shape(PURPLE));
        voice.setOnClickListener(v -> showVoice());
        header.addView(voice);
        root.addView(header);

        status = label("Локальная помощница",12,0xFFB7B6D4);
        status.setPadding(4,12,4,12);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this);
        messages.setOrientation(1);
        scroll.addView(messages);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(8,8,8,8);
        bar.setBackground(shape(PANEL));

        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFFAAAAAA);
        input.setHint("Напиши Лесли...");
        input.setBackgroundColor(Color.TRANSPARENT);
        bar.addView(input,new LinearLayout.LayoutParams(0,-2,1));

        Button send = new Button(this);
        send.setText("➤");
        send.setOnClickListener(v -> sendMessage());
        bar.addView(send);
        root.addView(bar);
    }

    void addMessage(String s, boolean user) {
        TextView t = label(s,16,Color.WHITE);
        t.setPadding(14,12,14,12);
        t.setBackground(shape(user ? 0xFF51418A : PANEL));
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,6,0,6);
        messages.addView(t,p);
    }

    void save(String s, boolean user) {
        try {
            JSONArray a = new JSONArray(prefs.getString("history","[]"));
            JSONObject o = new JSONObject();
            o.put("text",s);
            o.put("user",user);
            a.put(o);
            prefs.edit().putString("history",a.toString()).apply();
        } catch(Exception e) {}
    }

    void restoreHistory() {
        try {
            JSONArray a = new JSONArray(prefs.getString("history","[]"));
            for(int i=0;i<a.length();i++) {
                JSONObject o = a.getJSONObject(i);
                addMessage(o.getString("text"),o.getBoolean("user"));
            }
        } catch(Exception e) {}
        if(messages.getChildCount()==0)
            addMessage("Привет! Я Лесли 💜 Чем могу помочь?",false);
    }

    void sendMessage() {
        String q = input.getText().toString().trim();
        if(q.isEmpty()) return;
        input.setText("");
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(input.getWindowToken(),0);

        addMessage(q,true);
        save(q,true);
        status.setText("Лесли думает...");

        worker.execute(() -> {
            String answer;
            HttpURLConnection c = null;
            try {
                URL url = new URL("http://127.0.0.1:8080/v1/chat/completions");
                c = (HttpURLConnection)url.openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(10000);
                c.setReadTimeout(120000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json");

                JSONObject body = new JSONObject();
                body.put("model",
                    "unsloth/Qwen3.5-2B-GGUF/Qwen3.5-2B-Q4_K_M.gguf");
                body.put("messages",new JSONArray()
                    .put(new JSONObject()
                        .put("role","system")
                        .put("content","Тебя зовут Лесли. Ты дружелюбный русскоязычный помощник."))
                    .put(new JSONObject().put("role","user").put("content",q)));

                OutputStream os = c.getOutputStream();
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                os.close();

                int code = c.getResponseCode();
                InputStream stream = code < 400 ?
                    c.getInputStream() : c.getErrorStream();
                BufferedReader br = new BufferedReader(
                    new InputStreamReader(stream,StandardCharsets.UTF_8));
                StringBuilder result = new StringBuilder();
                String line;
                while((line=br.readLine())!=null) result.append(line);
                br.close();

                if(code >= 400) throw new Exception(result.toString());

                JSONObject response = new JSONObject(result.toString());
                answer = response.getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message")
                    .getString("content").trim();

            } catch(Exception e) {
                answer = "Не удалось связаться с Qwen. Проверь, что PocketPal открыт, модель загружена и Local API server включён.";
            } finally {
                if(c!=null) c.disconnect();
            }

            final String reply = answer;
            runOnUiThread(() -> {
                addMessage(reply,false);
                save(reply,false);
                status.setText("Лесли готова");
                if(voiceMode && tts!=null)
                    tts.speak(reply,TextToSpeech.QUEUE_FLUSH,null,"reply");
            });
        });
    }

    void showVoice() {
        voiceMode = true;
        root.removeAllViews();

        TextView back = label("‹  Назад в чат",18,Color.WHITE);
        back.setPadding(8,20,8,20);
        back.setOnClickListener(v -> {
            voiceMode=false;
            buildChat();
            restoreHistory();
        });
        root.addView(back);

        TextView title = label("Лесли 💜\n\nНажми кнопку и говори",24,Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title,new LinearLayout.LayoutParams(-1,0,1));

        Button mic = new Button(this);
        mic.setText("🎙 Начать говорить");
        mic.setOnClickListener(v -> startSpeech());
        root.addView(mic);
    }

    void startSpeech() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        try {
            startActivityForResult(i,42);
        } catch(Exception e) {
            Toast.makeText(this,"Распознавание речи недоступно",Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==42 && resultCode==RESULT_OK && data!=null) {
            ArrayList<String> r =
                data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(r!=null && !r.isEmpty()) {
                if(voiceMode) {
                    sendVoiceText(r.get(0));
                } else {
                    input.setText(r.get(0));
                    sendMessage();
                }
            }
        }
    }

    void sendVoiceText(String s) {
        voiceMode=false;
        buildChat();
        restoreHistory();
        input.setText(s);
        sendMessage();
        voiceMode=true;
    }

    @Override
    protected void onDestroy() {
        if(tts!=null) {
            tts.stop();
            tts.shutdown();
        }
        worker.shutdown();
        super.onDestroy();
    }
}
