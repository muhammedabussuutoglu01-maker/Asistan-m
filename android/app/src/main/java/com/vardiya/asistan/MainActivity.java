package com.vardiya.asistan;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int DOSYA_SEC = 1, DOSYA_KAYDET = 2, DINLE = 3;
    private static final String ADRES = "https://appassets.androidplatform.net/";

    private WebView web;
    private TextToSpeech tts;
    private boolean ttsHazir;
    private ValueCallback<Uri[]> secim;
    private byte[] bekleyen;

    public class Kopru {
        @JavascriptInterface
        public void kopyala(String t) {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("Asistan", t));
        }

        @JavascriptInterface
        public void oku(String t) {
            if (!ttsHazir) { mesaj("Sesli okuma bu telefonda hazır değil."); return; }
            // Motor tek seferde sınırlı uzunluk kabul eder
            int n = TextToSpeech.getMaxSpeechInputLength() - 1;
            for (int i = 0; i < t.length(); i += n) {
                tts.speak(t.substring(i, Math.min(t.length(), i + n)),
                        i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "o" + i);
            }
        }

        @JavascriptInterface
        public boolean konusuyor() { return ttsHazir && tts.isSpeaking(); }

        @JavascriptInterface
        public void sus() { if (ttsHazir) tts.stop(); }

        @JavascriptInterface
        public void dinle() {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
                try { startActivityForResult(i, DINLE); }
                catch (Exception e) { duyuldu(""); mesaj("Mikrofon açılamadı."); }
            });
        }

        @JavascriptInterface
        public void kaydet(String ad, String tur, String base64) {
            runOnUiThread(() -> {
                bekleyen = Base64.decode(base64, Base64.DEFAULT);
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(tur);
                i.putExtra(Intent.EXTRA_TITLE, ad);
                try { startActivityForResult(i, DOSYA_KAYDET); }
                catch (Exception e) { mesaj("Dosya kaydedilemedi."); }
            });
        }
    }

    private void mesaj(String t) {
        runOnUiThread(() -> Toast.makeText(this, t, Toast.LENGTH_LONG).show());
    }

    private void duyuldu(String t) {
        web.evaluateJavascript("window.__duyulan&&window.__duyulan(" + JSONObject.quote(t) + ")", null);
    }

    private String oku(String ad) throws Exception {
        try (InputStream in = getAssets().open(ad)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) ttsHazir = tts.setLanguage(new Locale("tr", "TR")) >= 0;
        });
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Kopru(), "Telefon");
        web.setBackgroundColor(0xFF04100D);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // tel: ve dış bağlantılar telefonun kendi uygulamasında açılır
                Uri u = r.getUrl();
                String a = "tel".equals(u.getScheme()) ? Intent.ACTION_DIAL : Intent.ACTION_VIEW;
                try { startActivity(new Intent(a, u)); } catch (Exception e) { mesaj("Açılamadı."); }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (secim != null) secim.onReceiveValue(null);
                secim = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try { startActivityForResult(i, DOSYA_SEC); }
                catch (Exception e) { secim = null; return false; }
                return true;
            }
        });
        setContentView(web);
        try {
            String html = oku("index.html").replaceFirst("<head>",
                    "<head><script>" + java.util.regex.Matcher.quoteReplacement(oku("android-kopru.js")) + "</script>");
            web.loadDataWithBaseURL(ADRES, html, "text/html", "UTF-8", null);
        } catch (Exception e) {
            mesaj("Uygulama açılamadı.");
        }
    }

    @Override
    protected void onActivityResult(int kod, int sonuc, Intent veri) {
        if (kod == DOSYA_SEC && secim != null) {
            secim.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(sonuc, veri));
            secim = null;
        } else if (kod == DOSYA_KAYDET && bekleyen != null) {
            if (sonuc == RESULT_OK && veri != null) {
                try (OutputStream out = getContentResolver().openOutputStream(veri.getData())) {
                    out.write(bekleyen);
                    mesaj("Kaydedildi.");
                } catch (Exception e) { mesaj("Dosya kaydedilemedi."); }
            }
            bekleyen = null;
        } else if (kod == DINLE) {
            String t = "";
            if (sonuc == RESULT_OK && veri != null) {
                java.util.ArrayList<String> l = veri.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (l != null && !l.isEmpty()) t = l.get(0);
            }
            duyuldu(t);
        }
    }

    @Override
    public void onBackPressed() { moveTaskToBack(true); }

    @Override
    protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
