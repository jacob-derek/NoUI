package dev.jacob.noui;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * NoUI v1 — launcher minimalista do Jacob.
 * Relógio fino + semana em círculos sobre o wallpaper, apps por comando.
 */
public class MainActivity extends Activity {

    private static final Locale PT = new Locale("pt", "BR");
    private static final int BRANCO = Color.parseColor("#F2F2F0");
    private static final int VERDE = Color.parseColor("#8FD694");
    private static final int CINZA = Color.argb(210, 255, 255, 255);
    private static final int CINZA_FRACO = Color.argb(140, 255, 255, 255);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<App> apps = new ArrayList<>();
    private final List<Linha> saida = new ArrayList<>();
    private final Map<String, String> apelidos = new HashMap<>();

    private LinearLayout topo;
    private TextView relogio;
    private TextView mesAno;
    private LinearLayout semana;
    private TextView bateriaTexto;
    private WifiIcon wifiIcon;
    private BateriaIcon bateriaIcon;
    private TextView saidaView;
    private LinearLayout historicoView;
    private final List<String> historico = new ArrayList<>();
    private LinearLayout listaApps;
    private LinearLayout linhasApps;
    private TextView listaTitulo;
    private Button botaoAnterior;
    private Button botaoProxima;
    private boolean listaVisivel = false;
    private int paginaApps = 1;
    private LinearLayout sugestoes;
    private GatinhaView gatinha;
    private boolean retomado = false;
    private EditText campo;
    private boolean tecladoAberto = false;
    private int bateriaPct = -1;
    private boolean carregando = false;
    private int ultimoDia = -1;

    private static class App {
        String rotulo;
        String normalizado;
        ComponentName componente;
    }

    private static class Linha {
        String texto;
        int cor;
        Linha(String texto, int cor) { this.texto = texto; this.cor = cor; }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------ ciclo

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        apelidos.put("zap", "whatsapp");
        apelidos.put("xadrez", "lichess");
        apelidos.put("camera", "camera");
        apelidos.put("fotos", "galeria");
        apelidos.put("misa", "muse");

        Window janela = getWindow();
        janela.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        janela.setStatusBarColor(Color.TRANSPARENT);
        janela.setNavigationBarColor(Color.TRANSPARENT);
        View decor = janela.getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        esconderStatusBar();

        carregarHistorico();
        setContentView(montarTela());
        desenharHistorico();
        carregarApps();
        registrarBateria();
        atualizarRelogio();
        handler.post(tick);

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() { voltar(); }
                    });
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        resetar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        retomado = true;
        esconderStatusBar();
        resetar();
        atualizarGatinha();
        atualizarRelogio();
        atualizarWifi();
    }

    @Override
    protected void onPause() {
        retomado = false;
        atualizarGatinha();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(bateriaReceiver); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        voltar();
    }

    private void voltar() {
        if (tecladoAberto || campo.hasFocus()) {
            fecharTeclado();
        } else if (listaVisivel) {
            fecharListaApps();
        }
        // Na home, voltar não sai do launcher.
    }

    private void resetar() {
        campo.setText("");
        campo.clearFocus();
        fecharTeclado();
        listaVisivel = false;
        if (listaApps != null) listaApps.setVisibility(View.GONE);
        if (saidaView != null) saidaView.setVisibility(View.VISIBLE);
        atualizarHistoricoVisibilidade();
        mostrarTopo(true);
        sugestoes.removeAllViews();
        atualizarGatinha();
    }

    /** A gatinha só passeia com a home visível: sem teclado e sem lista. */
    private void atualizarGatinha() {
        if (gatinha != null) {
            gatinha.definirAtiva(retomado && !tecladoAberto && !listaVisivel);
        }
    }

    private void esconderStatusBar() {
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = decor.getWindowInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.statusBars());
            }
        } else {
            decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    // ------------------------------------------------------------------- tela

    private View montarTela() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        conteudo.setPadding(dp(20), 0, dp(20), dp(14));
        raiz.addView(conteudo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        // Teclado: empurra o rodapé pra cima e esconde o topo.
        raiz.setOnApplyWindowInsetsListener((v, insets) -> {
            int ime = 0;
            int nav = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                nav = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                ime = insets.getSystemWindowInsetBottom();
            }
            // A barra fica acima da área de gestos/navegação e do teclado.
            conteudo.setPadding(dp(20), 0, dp(20), dp(14) + Math.max(ime, nav));
            boolean aberto = ime > dp(80);
            if (aberto != tecladoAberto) {
                tecladoAberto = aberto;
                mostrarTopo(!aberto && !listaVisivel);
                atualizarHistoricoVisibilidade();
                if (!aberto) campo.clearFocus();
                atualizarGatinha();
            }
            return insets;
        });

        topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.VERTICAL);
        conteudo.addView(topo, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        View espacoTopo = new View(this);
        topo.addView(espacoTopo, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(92)));

        // status: wifi | bateria% | ícone bateria
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER);
        wifiIcon = new WifiIcon(this);
        status.addView(wifiIcon, new LinearLayout.LayoutParams(dp(30), dp(22)));
        status.addView(separador());
        bateriaTexto = new TextView(this);
        bateriaTexto.setTextColor(BRANCO);
        bateriaTexto.setTextSize(21);
        bateriaTexto.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bateriaTexto.setText("--%");
        status.addView(bateriaTexto);
        status.addView(separador());
        bateriaIcon = new BateriaIcon(this);
        status.addView(bateriaIcon, new LinearLayout.LayoutParams(dp(34), dp(20)));
        topo.addView(status);

        relogio = new TextView(this);
        relogio.setTextColor(BRANCO);
        relogio.setTextSize(64);
        relogio.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        relogio.setGravity(Gravity.CENTER);
        relogio.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lpRelogio = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpRelogio.topMargin = dp(16);
        topo.addView(relogio, lpRelogio);

        mesAno = new TextView(this);
        mesAno.setTextColor(BRANCO);
        mesAno.setTextSize(13);
        mesAno.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mesAno.setLetterSpacing(0.34f);
        mesAno.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpMes = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpMes.topMargin = dp(18);
        topo.addView(mesAno, lpMes);

        semana = new LinearLayout(this);
        semana.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpSemana = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpSemana.topMargin = dp(26);
        topo.addView(semana, lpSemana);

        TextView diaLimpo = new TextView(this);
        diaLimpo.setText("DIA LIMPO.");
        diaLimpo.setTextColor(CINZA_FRACO);
        diaLimpo.setTextSize(11);
        diaLimpo.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        diaLimpo.setLetterSpacing(0.28f);
        diaLimpo.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lpLimpo = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpLimpo.topMargin = dp(14);
        topo.addView(diaLimpo, lpLimpo);

        FrameLayout area = new FrameLayout(this);
        conteudo.addView(area, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        saidaView = new TextView(this);
        saidaView.setTypeface(Typeface.MONOSPACE);
        saidaView.setTextSize(13.5f);
        saidaView.setLineSpacing(0, 1.5f);
        saidaView.setGravity(Gravity.BOTTOM);
        saidaView.setMinHeight(dp(74));
        saidaView.setMaxLines(5);
        saidaView.setOnClickListener(v -> abrirTeclado());
        FrameLayout.LayoutParams lpSaida = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lpSaida.gravity = Gravity.BOTTOM;
        area.addView(saidaView, lpSaida);

        // Histórico recente: texto tocável, sem ícones. Fica acima da saída.
        historicoView = new LinearLayout(this);
        historicoView.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams lpHistorico = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lpHistorico.gravity = Gravity.BOTTOM;
        lpHistorico.bottomMargin = dp(86);
        area.addView(historicoView, lpHistorico);

        // Lista do comando `apps`: linhas grandes, legíveis e tocáveis.
        listaApps = new LinearLayout(this);
        listaApps.setOrientation(LinearLayout.VERTICAL);
        listaApps.setVisibility(View.GONE);
        area.addView(listaApps, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        cabecalho.setMinimumHeight(dp(48));
        listaTitulo = new TextView(this);
        listaTitulo.setTextColor(VERDE);
        listaTitulo.setTextSize(15);
        listaTitulo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        cabecalho.addView(listaTitulo, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView fechar = new TextView(this);
        fechar.setText("×");
        fechar.setTextColor(CINZA);
        fechar.setTextSize(26);
        fechar.setGravity(Gravity.CENTER);
        fechar.setContentDescription("Fechar lista de aplicativos");
        fechar.setClickable(true);
        fechar.setOnClickListener(v -> fecharListaApps());
        cabecalho.addView(fechar, new LinearLayout.LayoutParams(dp(52), dp(52)));
        listaApps.addView(cabecalho);

        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.setVerticalScrollBarEnabled(false);
        linhasApps = new LinearLayout(this);
        linhasApps.setOrientation(LinearLayout.VERTICAL);
        rolagem.addView(linhasApps, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        listaApps.addView(rolagem, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout navegacao = new LinearLayout(this);
        navegacao.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpNav = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpNav.topMargin = dp(8);
        botaoAnterior = botaoNavegacao("‹ anterior");
        botaoAnterior.setOnClickListener(v -> mostrarApps(paginaApps - 1));
        LinearLayout.LayoutParams lpAnterior = new LinearLayout.LayoutParams(
                0, dp(52), 1f);
        lpAnterior.rightMargin = dp(6);
        navegacao.addView(botaoAnterior, lpAnterior);
        botaoProxima = botaoNavegacao("próxima ›");
        botaoProxima.setOnClickListener(v -> mostrarApps(paginaApps + 1));
        LinearLayout.LayoutParams lpProxima = new LinearLayout.LayoutParams(
                0, dp(52), 1f);
        lpProxima.leftMargin = dp(6);
        navegacao.addView(botaoProxima, lpProxima);
        listaApps.addView(navegacao, lpNav);

        FrameLayout faixaRodape = new FrameLayout(this);
        conteudo.addView(faixaRodape, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        gatinha = new GatinhaView(this);
        faixaRodape.addView(gatinha, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        sugestoes = new LinearLayout(this);
        sugestoes.setOrientation(LinearLayout.HORIZONTAL);
        sugestoes.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams lpSugestoes = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(32));
        lpSugestoes.gravity = Gravity.BOTTOM;
        faixaRodape.addView(sugestoes, lpSugestoes);

        View linha = new View(this);
        linha.setBackgroundColor(Color.argb(89, 255, 255, 255));
        conteudo.addView(linha, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setPadding(0, dp(8), 0, dp(4));
        barra.setMinimumHeight(dp(56));
        barra.setClickable(true);
        barra.setOnClickListener(v -> abrirTeclado());

        TextView prompt = new TextView(this);
        prompt.setText(">");
        prompt.setTextColor(VERDE);
        prompt.setTextSize(16);
        prompt.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        barra.addView(prompt);

        campo = new EditText(this);
        campo.setHint("ajuda");
        campo.setHintTextColor(Color.argb(89, 255, 255, 255));
        campo.setTextColor(BRANCO);
        campo.setTextSize(15);
        campo.setTypeface(Typeface.MONOSPACE);
        campo.setBackgroundColor(Color.TRANSPARENT);
        campo.setSingleLine(true);
        campo.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        campo.setImeOptions(EditorInfo.IME_ACTION_GO
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        campo.setPadding(dp(10), dp(6), 0, dp(6));
        campo.setFocusable(true);
        campo.setFocusableInTouchMode(true);
        campo.setCursorVisible(true);
        campo.setOnClickListener(v -> abrirTeclado());
        LinearLayout.LayoutParams lpCampo = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        barra.addView(campo, lpCampo);
        conteudo.addView(barra);

        campo.setOnEditorActionListener((v, actionId, event) -> {
            boolean enter = event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                executar(campo.getText().toString());
                campo.setText("");
                return true;
            }
            return false;
        });
        campo.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { atualizarSugestoes(); }
        });

        return raiz;
    }

    private View separador() {
        View v = new View(this);
        v.setBackgroundColor(Color.argb(89, 255, 255, 255));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.max(1, dp(1)), dp(22));
        lp.leftMargin = dp(14);
        lp.rightMargin = dp(14);
        v.setLayoutParams(lp);
        return v;
    }

    private void mostrarTopo(boolean mostrar) {
        if (mostrar) {
            if (topo.getVisibility() != View.VISIBLE) {
                topo.setVisibility(View.VISIBLE);
                topo.setAlpha(0f);
                topo.animate().alpha(1f).setDuration(180).start();
            }
        } else {
            topo.animate().alpha(0f).setDuration(150)
                    .withEndAction(() -> topo.setVisibility(View.GONE))
                    .start();
        }
    }

    private void abrirTeclado() {
        campo.requestFocus();
        campo.post(() -> {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && !imm.showSoftInput(campo, InputMethodManager.SHOW_IMPLICIT)) {
                imm.showSoftInput(campo, InputMethodManager.SHOW_FORCED);
            }
        });
    }

    private void fecharTeclado() {
        InputMethodManager imm =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(campo.getWindowToken(), 0);
    }

    // ------------------------------------------------------- relógio e status

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            atualizarRelogio();
            atualizarWifi();
            handler.postDelayed(this, 5000);
        }
    };

    private void atualizarRelogio() {
        Calendar agora = Calendar.getInstance();
        relogio.setText(new SimpleDateFormat("HH:mm", PT).format(agora.getTime()));
        if (agora.get(Calendar.DAY_OF_YEAR) != ultimoDia) {
            ultimoDia = agora.get(Calendar.DAY_OF_YEAR);
            String mes = new SimpleDateFormat("MMMM", PT)
                    .format(agora.getTime()).toUpperCase(PT);
            mesAno.setText("●  " + mes + " " + agora.get(Calendar.YEAR));
            montarSemana(agora);
        }
    }

    private void montarSemana(Calendar hoje) {
        semana.removeAllViews();
        SimpleDateFormat inicial = new SimpleDateFormat("EEEEE", PT);
        for (int i = -3; i <= 3; i++) {
            Calendar dia = (Calendar) hoje.clone();
            dia.add(Calendar.DAY_OF_MONTH, i);

            LinearLayout celula = new LinearLayout(this);
            celula.setOrientation(LinearLayout.VERTICAL);
            celula.setGravity(Gravity.CENTER_HORIZONTAL);

            TextView letra = new TextView(this);
            letra.setText(inicial.format(dia.getTime()).toUpperCase(PT));
            letra.setTextColor(CINZA_FRACO);
            letra.setTextSize(11);
            letra.setGravity(Gravity.CENTER);
            celula.addView(letra);

            TextView numero = new TextView(this);
            numero.setText(String.valueOf(dia.get(Calendar.DAY_OF_MONTH)));
            numero.setGravity(Gravity.CENTER);
            GradientDrawable circulo = new GradientDrawable();
            circulo.setShape(GradientDrawable.OVAL);
            int tamanho;
            if (i == 0) {
                circulo.setColor(BRANCO);
                numero.setTextColor(Color.parseColor("#111111"));
                numero.setTypeface(Typeface.DEFAULT_BOLD);
                numero.setTextSize(15);
                tamanho = dp(38);
            } else {
                circulo.setColor(Color.TRANSPARENT);
                circulo.setStroke(Math.max(1, dp(1)), Color.argb(89, 255, 255, 255));
                numero.setTextColor(CINZA);
                numero.setTextSize(14);
                tamanho = dp(34);
            }
            numero.setBackground(circulo);
            LinearLayout.LayoutParams lpNumero =
                    new LinearLayout.LayoutParams(tamanho, tamanho);
            lpNumero.topMargin = dp(8);
            celula.addView(numero, lpNumero);

            semana.addView(celula, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private final BroadcastReceiver bateriaReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int nivel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int escala = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            if (nivel >= 0 && escala > 0) bateriaPct = nivel * 100 / escala;
            carregando = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            bateriaTexto.setText(bateriaPct >= 0 ? bateriaPct + "%" : "--%");
            bateriaIcon.setNivel(bateriaPct);
        }
    };

    private void registrarBateria() {
        Intent sticky = registerReceiver(bateriaReceiver,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) bateriaReceiver.onReceive(this, sticky);
    }

    private void atualizarWifi() {
        boolean ligado = false;
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network rede = cm.getActiveNetwork();
                if (rede != null) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(rede);
                    ligado = caps != null && caps.hasTransport(
                            NetworkCapabilities.TRANSPORT_WIFI);
                }
            }
        } catch (Exception ignored) { }
        wifiIcon.setLigado(ligado);
    }

    // ------------------------------------------------------------------- apps

    private void carregarApps() {
        new Thread(() -> {
            List<App> encontrados = new ArrayList<>();
            try {
                PackageManager pm = getPackageManager();
                Intent busca = new Intent(Intent.ACTION_MAIN);
                busca.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> lista = pm.queryIntentActivities(busca, 0);
                Map<String, App> porNome = new LinkedHashMap<>();
                for (ResolveInfo info : lista) {
                    String pacote = info.activityInfo.packageName;
                    if (pacote.equals(getPackageName())) continue;
                    App app = new App();
                    app.rotulo = String.valueOf(info.loadLabel(pm));
                    app.normalizado = normalizar(app.rotulo);
                    app.componente = new ComponentName(pacote, info.activityInfo.name);
                    if (!porNome.containsKey(app.normalizado)) {
                        porNome.put(app.normalizado, app);
                    }
                }
                encontrados.addAll(porNome.values());
                Collections.sort(encontrados,
                        Comparator.comparing(a -> a.normalizado));
            } catch (Exception ignored) { }
            runOnUiThread(() -> {
                apps.clear();
                apps.addAll(encontrados);
            });
        }).start();
    }

    static String normalizar(String texto) {
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private List<App> prefixos(String consulta) {
        List<App> resultado = new ArrayList<>();
        for (App app : apps) {
            if (app.normalizado.startsWith(consulta)) {
                resultado.add(app);
                continue;
            }
            for (String palavra : app.normalizado.split(" ")) {
                if (palavra.startsWith(consulta)) {
                    resultado.add(app);
                    break;
                }
            }
        }
        return resultado;
    }

    private App exato(String consulta) {
        for (App app : apps) {
            if (app.normalizado.equals(consulta)) return app;
        }
        return null;
    }

    private void abrirApp(App app) {
        imprimir("abrindo " + app.rotulo + "…", VERDE);
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setComponent(app.componente);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(intent);
        } catch (Exception e) {
            imprimir("não consegui abrir " + app.rotulo + ".", CINZA);
        }
    }

    // --------------------------------------------------------------- comandos

    private void executar(String bruto) {
        String comando = bruto.trim();
        if (comando.isEmpty()) return;
        String consulta = normalizar(comando);
        saidaView.setMaxLines(5);
        imprimir("> " + comando, BRANCO);
        if (!consulta.equals("limpar") && !consulta.equals("limpa")
                && !consulta.equals("clear") && !consulta.equals("cls")) {
            registrarHistorico(comando);
        }

        if (consulta.startsWith("abrir ")) {
            consulta = consulta.substring(6).trim();
        }

        if (consulta.equals("apps") || consulta.startsWith("apps ")) {
            if (apps.isEmpty()) {
                imprimir("ainda carregando os apps…", CINZA);
                return;
            }
            int pagina = 1;
            if (consulta.length() > 5) {
                try {
                    pagina = Integer.parseInt(consulta.substring(5).trim());
                } catch (NumberFormatException ignored) { }
            }
            mostrarApps(pagina);
            return;
        }

        if (listaVisivel) fecharListaApps();

        switch (consulta) {
            case "ajuda":
            case "help":
            case "?":
                imprimir("whatsapp · lichess · camera · spotify", CINZA);
                imprimir("apps (toca pra abrir) · exportar · config", CINZA);
                imprimir("hora · bateria · limpar · miau", CINZA);
                return;
            case "limpar":
            case "limpa":
            case "clear":
            case "cls":
                historico.clear();
                salvarHistorico();
                desenharHistorico();
                saida.clear();
                imprimir("histórico limpo.", CINZA);
                return;
            case "exportar":
            case "copiar apps": {
                if (apps.isEmpty()) {
                    imprimir("ainda carregando os apps…", CINZA);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (App app : apps) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(app.rotulo);
                }
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("apps do NoUI", sb.toString()));
                    imprimir(apps.size() + " apps copiados. cola onde quiseres.", VERDE);
                } else {
                    imprimir("não consegui copiar.", CINZA);
                }
                return;
            }
            case "config":
            case "configuracoes":
                imprimir("abrindo Configurações…", VERDE);
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    imprimir("não consegui abrir as Configurações.", CINZA);
                }
                return;
            case "miau":
            case "gatinha":
            case "gato":
                if (gatinha != null) gatinha.carinho();
                return;
            case "hora":
                imprimir(new SimpleDateFormat("HH:mm:ss", PT)
                        .format(Calendar.getInstance().getTime()), VERDE);
                return;
            case "bateria":
                imprimir("bateria: " + (bateriaPct >= 0 ? bateriaPct + "%" : "?")
                        + (carregando ? " (carregando)" : ""), VERDE);
                return;
            default:
                break;
        }

        String alvo = apelidos.containsKey(consulta)
                ? apelidos.get(consulta) : consulta;

        App app = exato(alvo);
        if (app == null && !alvo.equals(consulta)) {
            app = exato(consulta);
        }
        if (app != null) {
            abrirApp(app);
            return;
        }

        List<App> candidatos = prefixos(alvo);
        if (candidatos.size() == 1) {
            abrirApp(candidatos.get(0));
            return;
        }
        if (candidatos.size() > 1) {
            StringBuilder sb = new StringBuilder("ambíguo: ");
            for (int i = 0; i < Math.min(6, candidatos.size()); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(candidatos.get(i).normalizado);
            }
            imprimir(sb.toString(), CINZA);
            return;
        }

        App perto = maisPerto(alvo);
        if (perto != null) {
            imprimir("não achei \"" + consulta + "\". quis dizer "
                    + perto.normalizado + "?", CINZA);
        } else {
            imprimir("não achei \"" + consulta + "\". tenta: ajuda", CINZA);
        }
    }

    private App maisPerto(String consulta) {
        App melhor = null;
        int melhorDist = Integer.MAX_VALUE;
        for (App app : apps) {
            int d = distancia(consulta, app.normalizado);
            if (d < melhorDist) {
                melhorDist = d;
                melhor = app;
            }
        }
        return melhorDist <= 2 ? melhor : null;
    }

    private static int distancia(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int custo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(
                        Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                        d[i - 1][j - 1] + custo);
            }
        }
        return d[a.length()][b.length()];
    }

    private Drawable fundoTocavel() {
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(Color.argb(38, 255, 255, 255));
        fundo.setCornerRadius(dp(14));
        fundo.setStroke(Math.max(1, dp(1)), Color.argb(40, 255, 255, 255));
        GradientDrawable mascara = new GradientDrawable();
        mascara.setColor(Color.WHITE);
        mascara.setCornerRadius(dp(14));
        return new RippleDrawable(
                ColorStateList.valueOf(Color.argb(72, 255, 255, 255)),
                fundo, mascara);
    }

    private Button botaoNavegacao(String texto) {
        Button botao = new Button(this);
        botao.setText(texto);
        botao.setAllCaps(false);
        botao.setTextColor(BRANCO);
        botao.setTextSize(16);
        botao.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        botao.setBackgroundColor(Color.TRANSPARENT);
        botao.setMinHeight(dp(52));
        botao.setMinimumHeight(dp(52));
        botao.setStateListAnimator(null);
        return botao;
    }

    private void mostrarApps(int pagina) {
        int porPagina = 8;
        int paginas = Math.max(1, (apps.size() + porPagina - 1) / porPagina);
        if (pagina < 1) pagina = 1;
        if (pagina > paginas) pagina = paginas;
        paginaApps = pagina;

        listaVisivel = true;
        listaApps.setVisibility(View.VISIBLE);
        saidaView.setVisibility(View.GONE);
        atualizarHistoricoVisibilidade();
        topo.animate().cancel();
        topo.setVisibility(View.GONE);
        campo.clearFocus();
        fecharTeclado();
        atualizarGatinha();

        listaTitulo.setText("apps " + pagina + "/" + paginas
                + " · " + apps.size() + " no total");

        linhasApps.removeAllViews();
        int inicio = (pagina - 1) * porPagina;
        int fim = Math.min(inicio + porPagina, apps.size());
        for (int i = inicio; i < fim; i++) {
            final App app = apps.get(i);
            TextView linha = new TextView(this);
            linha.setText(String.format(PT, "%02d  %s", i + 1, app.rotulo));
            linha.setTextColor(BRANCO);
            linha.setTextSize(21);
            linha.setTypeface(Typeface.MONOSPACE);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.setSingleLine(true);
            linha.setEllipsize(TextUtils.TruncateAt.END);
            linha.setPadding(dp(2), dp(6), dp(2), dp(6));
            linha.setMinHeight(dp(58));
            linha.setBackgroundColor(Color.TRANSPARENT);
            linha.setClickable(true);
            linha.setFocusable(true);
            linha.setContentDescription("Abrir " + app.rotulo);
            linha.setOnClickListener(v -> {
                registrarHistorico(app.normalizado);
                abrirApp(app);
            });
            LinearLayout.LayoutParams lpLinha = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            linhasApps.addView(linha, lpLinha);
            if (i < fim - 1) {
                View divisor = new View(this);
                divisor.setBackgroundColor(Color.argb(45, 255, 255, 255));
                linhasApps.addView(divisor, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
            }
        }

        botaoAnterior.setEnabled(pagina > 1);
        botaoAnterior.setAlpha(pagina > 1 ? 1f : 0.35f);
        botaoProxima.setEnabled(pagina < paginas);
        botaoProxima.setAlpha(pagina < paginas ? 1f : 0.35f);
    }

    private void fecharListaApps() {
        listaVisivel = false;
        listaApps.setVisibility(View.GONE);
        saidaView.setVisibility(View.VISIBLE);
        atualizarHistoricoVisibilidade();
        if (!tecladoAberto) mostrarTopo(true);
        atualizarGatinha();
    }

    private void atualizarSugestoes() {
        sugestoes.removeAllViews();
        String consulta = normalizar(campo.getText().toString());
        if (consulta.isEmpty()) return;
        int mostradas = 0;
        for (App app : prefixos(consulta)) {
            if (app.normalizado.equals(consulta)) continue;
            if (mostradas >= 3) break;
            Button botao = new Button(this);
            botao.setText(app.normalizado);
            botao.setAllCaps(false);
            botao.setTextColor(Color.argb(191, 255, 255, 255));
            botao.setTextSize(13.5f);
            botao.setTypeface(Typeface.MONOSPACE);
            botao.setBackgroundColor(Color.TRANSPARENT);
            botao.setPadding(0, 0, dp(14), 0);
            botao.setMinWidth(0);
            botao.setMinimumWidth(0);
            final String nome = app.normalizado;
            botao.setOnClickListener(v -> {
                campo.setText("");
                executar(nome);
            });
            sugestoes.addView(botao, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            mostradas++;
        }
    }

    // -------------------------------------------------------------- histórico

    private void carregarHistorico() {
        historico.clear();
        SharedPreferences prefs = getSharedPreferences("noui", MODE_PRIVATE);
        String salvo = prefs.getString("historico", "");
        if (salvo == null || salvo.isEmpty()) return;
        for (String item : salvo.split("\n")) {
            String limpo = item.trim();
            if (!limpo.isEmpty() && !historico.contains(limpo)) historico.add(limpo);
            if (historico.size() >= 6) break;
        }
    }

    private void salvarHistorico() {
        StringBuilder sb = new StringBuilder();
        for (String item : historico) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(item.replace("\n", " "));
        }
        getSharedPreferences("noui", MODE_PRIVATE).edit()
                .putString("historico", sb.toString()).apply();
    }

    private void registrarHistorico(String comando) {
        String item = comando.trim();
        if (item.isEmpty()) return;
        String chave = normalizar(item);
        if (!historico.isEmpty()
                && normalizar(historico.get(0)).equals(chave)) {
            return; // sem duplicar consecutivos
        }
        for (int i = historico.size() - 1; i >= 0; i--) {
            if (normalizar(historico.get(i)).equals(chave)) historico.remove(i);
        }
        historico.add(0, item);
        while (historico.size() > 6) historico.remove(historico.size() - 1);
        salvarHistorico();
        desenharHistorico();
    }

    private void atualizarHistoricoVisibilidade() {
        if (historicoView == null) return;
        boolean mostrar = !tecladoAberto && !listaVisivel && !historico.isEmpty();
        historicoView.setVisibility(mostrar ? View.VISIBLE : View.GONE);
    }

    private void desenharHistorico() {
        if (historicoView == null) return;
        historicoView.removeAllViews();
        if (!historico.isEmpty()) {
            TextView titulo = new TextView(this);
            titulo.setText("recentes");
            titulo.setTextColor(CINZA_FRACO);
            titulo.setTextSize(11);
            titulo.setTypeface(Typeface.MONOSPACE);
            titulo.setLetterSpacing(0.22f);
            titulo.setPadding(dp(2), 0, 0, dp(4));
            historicoView.addView(titulo);
        }
        for (String item : historico) {
            final String comando = item;
            TextView linha = new TextView(this);
            linha.setText("↺  " + item);
            linha.setTextColor(CINZA);
            linha.setTextSize(15);
            linha.setTypeface(Typeface.MONOSPACE);
            linha.setSingleLine(true);
            linha.setEllipsize(TextUtils.TruncateAt.END);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.setPadding(dp(2), dp(5), dp(2), dp(5));
            linha.setMinHeight(dp(40));
            linha.setClickable(true);
            linha.setFocusable(true);
            linha.setContentDescription("Repetir " + item);
            linha.setOnClickListener(v -> executar(comando));
            historicoView.addView(linha, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        atualizarHistoricoVisibilidade();
    }

    private void imprimir(String texto, int cor) {
        saida.add(new Linha(texto, cor));
        while (saida.size() > 24) saida.remove(0);
        desenharSaida();
    }

    private void desenharSaida() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < saida.size(); i++) {
            Linha linha = saida.get(i);
            int inicio = sb.length();
            sb.append(linha.texto);
            sb.setSpan(new ForegroundColorSpan(linha.cor), inicio, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (i < saida.size() - 1) sb.append("\n");
        }
        saidaView.setText(sb);
    }

    // --------------------------------------------------------------- gatinha

    /**
     * A gatinha do JDev (mesma skin tortoiseshell da JBar, sprites de
     * jcatsprite.py) passeando sobre a linha da barra de comando.
     * Desenhada por código, ~9 fps, só com a home visível.
     */
    private class GatinhaView extends View {
        private static final int ANDA = 0;
        private static final int SENTA = 1;
        private static final int DORME = 2;

        private final String[][][] quadros = {
            { // anda
                {
                    ".........F....F.",
                    ".........FF..FF.",
                    ".........FWFFWF.",
                    ".........FYFFYF.",
                    "..K..GGGGFFFFFFN",
                    ".KK.GGKGGMGWW...",
                    "..KGGMGGKGGGWW..",
                    "...GGGMGGGKGGG..",
                    "...PP.......PP..",
                    "...PP.......PP..",
                    "...PP.......CC..",
                    "................",
                },
                {
                    ".........F....F.",
                    ".........FF..FF.",
                    ".........FWFFWF.",
                    ".........FYFFYF.",
                    "..K..GGGGFFFFFFN",
                    ".KK.GGKGGMGWW...",
                    "..KGGMGGKGGGWW..",
                    "...GGGMGGGKGGG..",
                    ".....PP...PP....",
                    ".....PP...PP....",
                    ".....PP...CC....",
                    "................",
                },
            },
            { // senta (rabo balança)
                {
                    "........F....F..",
                    "........FF..FF..",
                    "........FWFFWF..",
                    "........FYFFYF..",
                    "........FFFNFF..",
                    ".......GWWWGG...",
                    "......GGWWWKGG..",
                    "......GKGGMGGK..",
                    ".....GGMGGKGGGG.",
                    ".KK.GGGGGGGGGPC.",
                    "K..KGGGGGGGGGPP.",
                    ".KKKPPPPPPPPPP..",
                },
                {
                    "........F....F..",
                    "........FF..FF..",
                    "........FWFFWF..",
                    "........FYFFYF..",
                    "........FFFNFF..",
                    ".......GWWWGG...",
                    "......GGWWWKGG..",
                    "......GKGGMGGK..",
                    ".....GGMGGKGGGG.",
                    "KK..GGGGGGGGGPC.",
                    ".K.KGGGGGGGGGPP.",
                    "..KKPPPPPPPPPP..",
                },
            },
            { // dorme
                {
                    "................",
                    "..............Z.",
                    ".............ZZ.",
                    "................",
                    ".........F..F...",
                    ".....GGGGFFFFFF.",
                    "....GKGGGFWFFWF.",
                    "...GGMGGKGGGFFFN",
                    "..GKGGGMGGKGGWW.",
                    ".KGGGGGMGGGGGGC.",
                    "KKKGGGGGGGGGGPP.",
                    ".KKKPPPPPPPPPP..",
                },
                {
                    "..............Z.",
                    ".............ZZ.",
                    "................",
                    "................",
                    ".........F..F...",
                    ".....GGGGFFFFFF.",
                    "....GKGGGFWFFWF.",
                    "...GGMGGKGGGFFFN",
                    "..GKGGGMGGKGGWW.",
                    ".KGGGGGMGGGGGGC.",
                    "KKKGGGGGGGGGGPP.",
                    ".KKKPPPPPPPPPP..",
                },
            },
        };

        private final String[] coracao = {
            ".H.H.",
            "HHHHH",
            ".HHH.",
            "..H..",
        };

        private class Pegada {
            float x;
            float y;
            float idade;
            Pegada(float x, float y) { this.x = x; this.y = y; }
        }

        private final Paint paint = new Paint();
        private final Random rng = new Random();
        private final List<Pegada> pegadas = new ArrayList<>();

        private boolean ativa = false;
        private boolean posicionada = false;
        private int estado = SENTA;
        private int quadro = 0;
        private int dir = 1;
        private float x = 0f;
        private float tEstado = 2.5f;
        private float tQuadro = 0f;
        private float tCoracao = 0f;
        private float tPegada = 0f;
        private float tempo = 0f;
        private boolean pegadaLado = false;
        private long ultimoPasso = 0L;

        GatinhaView(Context context) {
            super(context);
            setContentDescription("Gatinha do NoUI");
        }

        private float pixel() {
            return getResources().getDisplayMetrics().density * 3f;
        }

        private float largura() {
            return 16f * pixel();
        }

        void definirAtiva(boolean valor) {
            if (ativa == valor) {
                setVisibility(valor ? View.VISIBLE : View.GONE);
                return;
            }
            ativa = valor;
            setVisibility(valor ? View.VISIBLE : View.GONE);
            handler.removeCallbacks(passo);
            if (valor) {
                ultimoPasso = System.nanoTime();
                handler.postDelayed(passo, 110);
                invalidate();
            }
        }

        void carinho() {
            estado = SENTA;
            tEstado = 3f;
            tCoracao = 2f;
            imprimir("miau ♡", Color.parseColor("#E8A0B4"));
            invalidate();
        }

        private final Runnable passo = new Runnable() {
            @Override
            public void run() {
                if (!ativa) return;
                long agora = System.nanoTime();
                float dt = Math.min(0.3f, (agora - ultimoPasso) / 1_000_000_000f);
                ultimoPasso = agora;
                avancar(dt);
                invalidate();
                handler.postDelayed(this, 110);
            }
        };

        private void mudar(int novo) {
            estado = novo;
            quadro = 0;
            tQuadro = 0f;
            if (novo == ANDA) tEstado = 2f + rng.nextFloat() * 4f;
            else if (novo == DORME) tEstado = 10f + rng.nextFloat() * 12f;
            else tEstado = 3f + rng.nextFloat() * 5f;
        }

        private void decidir() {
            float r = rng.nextFloat();
            if (estado == SENTA) {
                if (r < 0.55f) {
                    if (rng.nextFloat() < 0.4f) dir = -dir;
                    mudar(ANDA);
                } else if (r < 0.8f) {
                    mudar(DORME);
                } else {
                    mudar(SENTA);
                }
            } else if (estado == ANDA) {
                if (r < 0.35f) {
                    dir = -dir;
                    mudar(ANDA);
                } else {
                    mudar(SENTA);
                }
            } else {
                mudar(SENTA);
            }
        }

        private void avancar(float dt) {
            tempo += dt;
            tCoracao = Math.max(0f, tCoracao - dt);

            for (int i = pegadas.size() - 1; i >= 0; i--) {
                pegadas.get(i).idade += dt;
                if (pegadas.get(i).idade > 2.6f) pegadas.remove(i);
            }

            float intervalo = estado == ANDA ? 0.22f
                    : estado == DORME ? 0.9f : 0.7f;
            tQuadro += dt;
            if (tQuadro >= intervalo) {
                tQuadro -= intervalo;
                quadro ^= 1;
            }

            float minX = dp(2);
            float maxX = getWidth() - largura() - dp(2);
            if (maxX <= minX) return;
            if (!posicionada) {
                x = minX + (maxX - minX) * (0.25f + rng.nextFloat() * 0.5f);
                posicionada = true;
            }
            x = Math.max(minX, Math.min(maxX, x));

            if (estado == ANDA) {
                x += dir * dp(30) * dt;
                tPegada += dt;
                if (tPegada >= 0.45f) {
                    tPegada = 0f;
                    pegadaLado = !pegadaLado;
                    float atras = dir > 0 ? x + dp(10) : x + largura() - dp(10);
                    pegadas.add(new Pegada(atras,
                            getHeight() - dp(pegadaLado ? 3 : 7)));
                    while (pegadas.size() > 14) pegadas.remove(0);
                }
                if (x <= minX || x >= maxX) {
                    x = Math.max(minX, Math.min(maxX, x));
                    dir = -dir;
                    mudar(SENTA);
                    return;
                }
            }

            tEstado -= dt;
            if (tEstado <= 0f) decidir();
        }

        private int corDe(char c) {
            switch (c) {
                case 'G': return Color.parseColor("#55555C");
                case 'K': return Color.parseColor("#C8894A");
                case 'M': return Color.parseColor("#8A5A36");
                case 'C': return Color.parseColor("#DCC6A2");
                case 'W': return Color.parseColor("#F4F0E6");
                case 'F': return Color.parseColor("#2E2E34");
                case 'Y': return Color.parseColor("#F0B020");
                case 'N': return Color.parseColor("#B06A6A");
                case 'P': return Color.parseColor("#2A2A2F");
                case 'Z': return Color.parseColor("#7DCFFF");
                case 'H': return Color.parseColor("#E0566A");
                default: return Color.TRANSPARENT;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!posicionada) return;
            float px = pixel();
            float baseY = getHeight() - 11.5f * px;

            // pegadinhas sutis atrás dela
            paint.setStyle(Paint.Style.FILL);
            for (Pegada pegada : pegadas) {
                float vida = 1f - pegada.idade / 2.6f;
                paint.setColor(Color.argb((int) (78 * vida), 255, 255, 255));
                canvas.drawOval(pegada.x - dp(3.5f), pegada.y - dp(2.5f),
                        pegada.x + dp(3.5f), pegada.y + dp(3), paint);
                for (int i = -1; i <= 1; i++) {
                    float tx = pegada.x + i * dp(4);
                    float ty = pegada.y - dp(4.5f) + (i == 0 ? -dp(1.5f) : 0);
                    canvas.drawCircle(tx, ty, dp(1.6f), paint);
                }
            }

            // sombrinha pra ela não sumir no wallpaper escuro
            paint.setColor(Color.argb(105, 0, 0, 0));
            canvas.drawOval(x + dp(5), getHeight() - dp(4),
                    x + largura() - dp(5), getHeight() + dp(2), paint);

            boolean piscando = estado != DORME && (tempo % 3.4f) > 3.25f;
            String[] linhas = quadros[estado][quadro];
            for (int linha = 0; linha < linhas.length; linha++) {
                String texto = linhas[linha];
                for (int coluna = 0; coluna < texto.length(); coluna++) {
                    char c = texto.charAt(coluna);
                    if (c == '.') continue;
                    int col = dir > 0 ? coluna : 15 - coluna;
                    float esquerda = x + col * px;
                    float topoPx = baseY + linha * px;
                    // halo clarinho de 1px: recorta a silhueta do fundo
                    paint.setColor(Color.argb(34, 255, 255, 255));
                    canvas.drawRect(esquerda - dp(0.6f), topoPx - dp(0.6f),
                            esquerda + px + dp(0.6f), topoPx + px + dp(0.6f),
                            paint);
                    paint.setColor(piscando && c == 'Y' ? corDe('F') : corDe(c));
                    canvas.drawRect(esquerda, topoPx,
                            esquerda + px, topoPx + px, paint);
                }
            }

            // coração do carinho, subindo e sumindo
            if (tCoracao > 0f) {
                float progresso = 1f - tCoracao / 2f;
                float centroCabeca = x + largura()
                        * (estado == ANDA ? (dir > 0 ? 0.72f : 0.28f) : 0.55f);
                float corX = centroCabeca - 2.5f * px;
                float corY = baseY - dp(15) - progresso * dp(9);
                int alpha = (int) (255 * Math.min(1f, tCoracao / 0.6f));
                paint.setColor(Color.argb(alpha, 224, 86, 106));
                for (int linha = 0; linha < coracao.length; linha++) {
                    for (int coluna = 0; coluna < coracao[linha].length(); coluna++) {
                        if (coracao[linha].charAt(coluna) != 'H') continue;
                        canvas.drawRect(corX + coluna * px, corY + linha * px,
                                corX + (coluna + 1) * px,
                                corY + (linha + 1) * px, paint);
                    }
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent evento) {
            if (evento.getAction() == MotionEvent.ACTION_DOWN && posicionada) {
                float px = pixel();
                float baseY = getHeight() - 11.5f * px;
                boolean dentro = evento.getX() >= x - dp(8)
                        && evento.getX() <= x + largura() + dp(8)
                        && evento.getY() >= baseY - dp(10)
                        && evento.getY() <= getHeight();
                if (dentro) {
                    performHapticFeedback(
                            android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    carinho();
                    return true;
                }
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ ícones

    private class WifiIcon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean ligado = false;

        WifiIcon(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setLigado(boolean valor) {
            if (ligado != valor) {
                ligado = valor;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setColor(ligado ? BRANCO : Color.argb(80, 255, 255, 255));
            float w = getWidth();
            float h = getHeight();
            Path caminho = new Path();
            caminho.moveTo(dp(2), dp(4));
            caminho.quadTo(w / 2f, -dp(4), w - dp(2), dp(4));
            caminho.lineTo(w / 2f, h - dp(2));
            caminho.close();
            canvas.drawPath(caminho, paint);
        }
    }

    private class BateriaIcon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int nivel = -1;

        BateriaIcon(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
        }

        void setNivel(int valor) {
            nivel = valor;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            paint.setColor(BRANCO);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRoundRect(dp(1), dp(2), w - dp(5), h - dp(2),
                    dp(3), dp(3), paint);
            canvas.drawLine(w - dp(2), h * 0.35f, w - dp(2), h * 0.65f, paint);
            if (nivel >= 0) {
                int barras = Math.max(0, Math.min(4,
                        (int) Math.round(nivel / 25.0)));
                paint.setStyle(Paint.Style.FILL);
                float larguraBarra = (w - dp(12)) / 4f;
                for (int i = 0; i < barras; i++) {
                    float x = dp(4) + i * (larguraBarra + dp(1));
                    canvas.drawRect(x, dp(5), x + larguraBarra - dp(1),
                            h - dp(5), paint);
                }
            }
        }
    }
}
