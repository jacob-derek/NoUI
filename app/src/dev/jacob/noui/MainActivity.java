package dev.jacob.noui;

import android.app.Activity;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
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
import android.media.AudioManager;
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
 * NoUI — launcher minimalista do Jacob.
 * Home em quadrados translúcidos com cores do wallpaper e apps por comando.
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
    private TextView carregandoTexto;
    private TextView bateriaTexto;
    private WifiIcon wifiIcon;
    private BateriaIcon bateriaIcon;
    private LinearLayout playerView;
    private TextView playerTitulo;
    private TextView playerBotao;
    private final List<View> caixas = new ArrayList<>();
    private final List<TextView> textosPrincipais = new ArrayList<>();
    private final List<TextView> textosFracos = new ArrayList<>();
    private final List<TextView> textosAcento = new ArrayList<>();
    private int corTexto = Color.parseColor("#FFF8EF");
    private int corTextoFraco = Color.argb(190, 255, 248, 239);
    private int corAcento = Color.parseColor("#FFD9A8");
    private int corTextoAcento = Color.parseColor("#35263A");
    private int corCaixa = Color.argb(42, 255, 248, 239);
    private int corBorda = Color.argb(58, 255, 248, 239);
    private int assinaturaPaleta = 0;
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
    private LinearLayout notaView;
    private EditText notaCampo;
    private boolean notaVisivel = false;
    private LinearLayout leituraView;
    private TextView leituraTexto;
    private boolean leituraVisivel = false;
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
        atualizarPaletaWallpaper();
        setContentView(montarTela());
        desenharHistorico();
        carregarApps();
        registrarBateria();
        atualizarRelogio();
        atualizarPlayer();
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
        if (atualizarPaletaWallpaper()) aplicarPaleta();
        atualizarPlayer();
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
        if (notaVisivel) {
            fecharNota();
        } else if (leituraVisivel) {
            fecharLeitura();
        } else if (tecladoAberto || campo.hasFocus()) {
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
        notaVisivel = false;
        if (notaView != null) notaView.setVisibility(View.GONE);
        leituraVisivel = false;
        if (leituraView != null) leituraView.setVisibility(View.GONE);
        if (saidaView != null) saidaView.setVisibility(View.VISIBLE);
        atualizarHistoricoVisibilidade();
        atualizarPlayerVisibilidade();
        mostrarTopo(true);
        sugestoes.removeAllViews();
        atualizarGatinha();
    }

    /** A gatinha só passeia com a home visível: sem teclado e sem lista. */
    private void atualizarGatinha() {
        if (gatinha != null) {
            gatinha.definirAtiva(retomado && !tecladoAberto && !listaVisivel
                    && !notaVisivel && !leituraVisivel);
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

    private GradientDrawable fundoQuadrado() {
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(corCaixa);
        fundo.setCornerRadius(dp(18));
        fundo.setStroke(Math.max(1, dp(1)), corBorda);
        return fundo;
    }

    private LinearLayout quadrado(int orientacao) {
        LinearLayout caixa = new LinearLayout(this);
        caixa.setOrientation(orientacao);
        caixa.setPadding(dp(16), dp(14), dp(16), dp(14));
        caixa.setBackground(fundoQuadrado());
        caixas.add(caixa);
        return caixa;
    }

    private LinearLayout.LayoutParams paramsQuadrado(boolean margemBaixo) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        if (margemBaixo) lp.bottomMargin = dp(12);
        return lp;
    }

    private TextView textoPrincipal(float tamanho) {
        TextView texto = new TextView(this);
        texto.setTextColor(corTexto);
        texto.setTextSize(tamanho);
        textosPrincipais.add(texto);
        return texto;
    }

    private TextView textoFraco(float tamanho) {
        TextView texto = new TextView(this);
        texto.setTextColor(corTextoFraco);
        texto.setTextSize(tamanho);
        textosFracos.add(texto);
        return texto;
    }

    private View montarTela() {
        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        conteudo.setPadding(dp(20), dp(20), dp(20), dp(14));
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
            conteudo.setPadding(dp(20), dp(20), dp(20),
                    dp(14) + Math.max(ime, nav));
            boolean aberto = ime > dp(80);
            if (aberto != tecladoAberto) {
                tecladoAberto = aberto;
                mostrarTopo(!aberto && !listaVisivel);
                atualizarHistoricoVisibilidade();
                atualizarPlayerVisibilidade();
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

        // Status: carregando à esquerda, wifi e bateria em pé à direita.
        LinearLayout status = quadrado(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(16), dp(10), dp(16), dp(10));
        carregandoTexto = textoPrincipal(16);
        carregandoTexto.setText("⚡");
        carregandoTexto.setGravity(Gravity.CENTER);
        carregandoTexto.setVisibility(View.INVISIBLE);
        carregandoTexto.setContentDescription("Carregando");
        status.addView(carregandoTexto, new LinearLayout.LayoutParams(dp(28), dp(28)));
        View respiroStatus = new View(this);
        status.addView(respiroStatus, new LinearLayout.LayoutParams(0, 1, 1f));
        wifiIcon = new WifiIcon(this);
        wifiIcon.setContentDescription("Wi-Fi");
        status.addView(wifiIcon, new LinearLayout.LayoutParams(dp(28), dp(22)));
        bateriaIcon = new BateriaIcon(this);
        bateriaIcon.setContentDescription("Bateria");
        LinearLayout.LayoutParams lpBateriaIcon = new LinearLayout.LayoutParams(dp(16), dp(28));
        lpBateriaIcon.leftMargin = dp(14);
        status.addView(bateriaIcon, lpBateriaIcon);
        bateriaTexto = textoPrincipal(14);
        bateriaTexto.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bateriaTexto.setText("--%");
        LinearLayout.LayoutParams lpBateriaTexto = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpBateriaTexto.leftMargin = dp(7);
        status.addView(bateriaTexto, lpBateriaTexto);
        topo.addView(status, paramsQuadrado(true));

        // Relógio grosso + data.
        LinearLayout relogioCaixa = quadrado(LinearLayout.VERTICAL);
        relogio = textoPrincipal(68);
        relogio.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        relogio.setIncludeFontPadding(false);
        relogio.setLetterSpacing(-0.04f);
        relogioCaixa.addView(relogio);
        mesAno = textoFraco(15);
        LinearLayout.LayoutParams lpData = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpData.topMargin = dp(6);
        relogioCaixa.addView(mesAno, lpData);
        topo.addView(relogioCaixa, paramsQuadrado(true));

        // Semana em quadradinhos, hoje destacado.
        LinearLayout semanaCaixa = quadrado(LinearLayout.VERTICAL);
        semana = new LinearLayout(this);
        semana.setOrientation(LinearLayout.HORIZONTAL);
        semanaCaixa.addView(semana, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        topo.addView(semanaCaixa, paramsQuadrado(true));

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

        // Recentes em quadrado, com símbolos.
        historicoView = quadrado(LinearLayout.VERTICAL);
        historicoView.setPadding(dp(16), dp(10), dp(16), dp(10));
        FrameLayout.LayoutParams lpHistorico = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lpHistorico.gravity = Gravity.BOTTOM;
        lpHistorico.bottomMargin = dp(86);
        area.addView(historicoView, lpHistorico);

        // Lista do comando `apps`: linhas grandes, legíveis e tocáveis.
        listaApps = quadrado(LinearLayout.VERTICAL);
        listaApps.setVisibility(View.GONE);
        area.addView(listaApps, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        cabecalho.setMinimumHeight(dp(48));
        listaTitulo = new TextView(this);
        listaTitulo.setTextColor(corAcento);
        listaTitulo.setTextSize(15);
        listaTitulo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        textosAcento.add(listaTitulo);
        cabecalho.addView(listaTitulo, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView fechar = textoFraco(26);
        fechar.setText("×");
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

        sugestoes = new LinearLayout(this);
        sugestoes.setOrientation(LinearLayout.HORIZONTAL);
        sugestoes.setGravity(Gravity.CENTER_VERTICAL);
        sugestoes.setMinimumHeight(dp(32));
        conteudo.addView(sugestoes, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));

        // Player acima do comando: só nome + pausar/play.
        playerView = quadrado(LinearLayout.HORIZONTAL);
        playerView.setGravity(Gravity.CENTER_VERTICAL);
        playerView.setPadding(dp(16), dp(10), dp(12), dp(10));
        playerTitulo = textoPrincipal(16);
        playerTitulo.setText("♪ nada tocando");
        playerTitulo.setSingleLine(true);
        playerTitulo.setEllipsize(TextUtils.TruncateAt.END);
        playerTitulo.setClickable(true);
        playerTitulo.setOnClickListener(v -> tocarPlayer());
        playerView.addView(playerTitulo, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        playerBotao = textoPrincipal(17);
        playerBotao.setText("▶");
        playerBotao.setGravity(Gravity.CENTER);
        playerBotao.setClickable(true);
        playerBotao.setContentDescription("Pausar ou retomar música");
        playerBotao.setOnClickListener(v -> tocarPlayer());
        LinearLayout.LayoutParams lpPlayerBotao = new LinearLayout.LayoutParams(dp(46), dp(46));
        lpPlayerBotao.leftMargin = dp(12);
        playerView.addView(playerBotao, lpPlayerBotao);
        conteudo.addView(playerView, paramsQuadrado(true));
        atualizarFundoBotaoPlayer();

        // Comando embaixo de tudo, com a gatinha dentro do quadrado.
        LinearLayout barra = quadrado(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setPadding(dp(16), dp(8), dp(8), dp(8));
        barra.setMinimumHeight(dp(60));
        barra.setClickable(true);
        barra.setOnClickListener(v -> abrirTeclado());

        TextView prompt = new TextView(this);
        prompt.setText("›");
        prompt.setTextColor(corAcento);
        prompt.setTextSize(18);
        prompt.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        textosAcento.add(prompt);
        barra.addView(prompt);

        campo = new EditText(this);
        campo.setHint("digitar comando");
        campo.setHintTextColor(corTextoFraco);
        campo.setTextColor(corTexto);
        campo.setTextSize(15);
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
        barra.addView(campo, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        gatinha = new GatinhaView(this);
        barra.addView(gatinha, new LinearLayout.LayoutParams(dp(76), dp(44)));
        conteudo.addView(barra, paramsQuadrado(false));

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

        montarNota(raiz);
        montarLeitura(raiz);
        return raiz;
    }

    private TextView tituloOverlay(String texto, int cor) {
        TextView titulo = new TextView(this);
        titulo.setText(texto);
        titulo.setTextColor(cor);
        titulo.setTextSize(15);
        titulo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        return titulo;
    }

    private TextView fecharOverlay(String descricao, int cor, View.OnClickListener acao) {
        TextView fechar = new TextView(this);
        fechar.setText("×");
        fechar.setTextColor(cor);
        fechar.setTextSize(28);
        fechar.setGravity(Gravity.CENTER);
        fechar.setContentDescription(descricao);
        fechar.setClickable(true);
        fechar.setOnClickListener(acao);
        return fechar;
    }

    private void montarNota(FrameLayout raiz) {
        notaView = new LinearLayout(this);
        notaView.setOrientation(LinearLayout.VERTICAL);
        notaView.setVisibility(View.GONE);
        notaView.setBackgroundColor(Color.parseColor("#101312"));
        notaView.setPadding(dp(20), dp(42), dp(20), dp(20));

        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        cabecalho.addView(tituloOverlay("nota.txt · JCode reduzido", VERDE),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cabecalho.addView(fecharOverlay("Fechar nota", CINZA, v -> fecharNota()),
                new LinearLayout.LayoutParams(dp(52), dp(52)));
        notaView.addView(cabecalho);

        TextView estado = new TextView(this);
        estado.setText("anotações · salva sozinho");
        estado.setTextColor(CINZA_FRACO);
        estado.setTextSize(12);
        estado.setTypeface(Typeface.MONOSPACE);
        notaView.addView(estado);

        notaCampo = new EditText(this);
        notaCampo.setTextColor(BRANCO);
        notaCampo.setHintTextColor(CINZA_FRACO);
        notaCampo.setHint("escreve aqui…");
        notaCampo.setTextSize(17);
        notaCampo.setTypeface(Typeface.MONOSPACE);
        notaCampo.setBackgroundColor(Color.TRANSPARENT);
        notaCampo.setGravity(Gravity.TOP | Gravity.START);
        notaCampo.setSingleLine(false);
        notaCampo.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        notaCampo.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        notaCampo.setPadding(0, dp(18), 0, dp(18));
        notaCampo.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                if (notaVisivel) salvarNota(s.toString());
            }
        });
        notaView.addView(notaCampo, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        raiz.addView(notaView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private String lerNotaSalva() {
        String nota = getSharedPreferences("noui", MODE_PRIVATE)
                .getString("nota", "");
        return nota == null ? "" : nota;
    }

    private void salvarNota(String texto) {
        getSharedPreferences("noui", MODE_PRIVATE).edit()
                .putString("nota", texto).apply();
    }

    private void abrirNota(String acrescimo) {
        String nota = lerNotaSalva();
        if (acrescimo != null && !acrescimo.trim().isEmpty()) {
            if (!nota.isEmpty() && !nota.endsWith("\n")) nota += "\n";
            nota += acrescimo.trim();
            salvarNota(nota);
        }
        notaVisivel = true;
        notaView.setVisibility(View.VISIBLE);
        notaCampo.setText(nota);
        notaCampo.setSelection(notaCampo.length());
        atualizarHistoricoVisibilidade();
        atualizarGatinha();
        notaCampo.requestFocus();
        notaCampo.post(() -> {
            InputMethodManager imm = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(notaCampo,
                    InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void fecharNota() {
        if (notaCampo != null) salvarNota(notaCampo.getText().toString());
        notaVisivel = false;
        if (notaView != null) notaView.setVisibility(View.GONE);
        fecharTeclado();
        campo.clearFocus();
        atualizarHistoricoVisibilidade();
        atualizarGatinha();
        imprimir("nota salva.", CINZA);
    }

    private void montarLeitura(FrameLayout raiz) {
        leituraView = new LinearLayout(this);
        leituraView.setOrientation(LinearLayout.VERTICAL);
        leituraView.setVisibility(View.GONE);
        leituraView.setBackgroundColor(Color.parseColor("#E8E2D4"));
        leituraView.setPadding(dp(24), dp(42), dp(24), dp(24));

        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        cabecalho.addView(tituloOverlay("leitura", Color.parseColor("#222222")),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cabecalho.addView(fecharOverlay("Fechar leitura",
                        Color.parseColor("#444444"), v -> fecharLeitura()),
                new LinearLayout.LayoutParams(dp(52), dp(52)));
        leituraView.addView(cabecalho);

        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.setVerticalScrollBarEnabled(false);
        leituraTexto = new TextView(this);
        leituraTexto.setTextColor(Color.parseColor("#171717"));
        leituraTexto.setTextSize(24);
        leituraTexto.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        leituraTexto.setLineSpacing(0, 1.45f);
        leituraTexto.setPadding(0, dp(24), 0, dp(32));
        rolagem.addView(leituraTexto, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        leituraView.addView(rolagem, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        raiz.addView(leituraView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void abrirLeitura(String texto) {
        String conteudo = texto == null ? "" : texto.trim();
        if (conteudo.isEmpty()) conteudo = lerNotaSalva().trim();
        if (conteudo.isEmpty()) conteudo = "nada para ler ainda.\n\nusa: nota algum texto";
        leituraTexto.setText(conteudo);
        leituraVisivel = true;
        leituraView.setVisibility(View.VISIBLE);
        fecharTeclado();
        campo.clearFocus();
        atualizarHistoricoVisibilidade();
        atualizarGatinha();
    }

    private void fecharLeitura() {
        leituraVisivel = false;
        if (leituraView != null) leituraView.setVisibility(View.GONE);
        atualizarHistoricoVisibilidade();
        atualizarGatinha();
    }

    // ------------------------------------------------------- cores do wallpaper

    private static double luminancia(int cor) {
        return 0.2126 * Color.red(cor) + 0.7152 * Color.green(cor)
                + 0.0722 * Color.blue(cor);
    }

    private static int misturar(int a, int b, float parteB) {
        float parteA = 1f - parteB;
        return Color.rgb(
                Math.round(Color.red(a) * parteA + Color.red(b) * parteB),
                Math.round(Color.green(a) * parteA + Color.green(b) * parteB),
                Math.round(Color.blue(a) * parteA + Color.blue(b) * parteB));
    }

    private static int comAlpha(int cor, int alpha) {
        return Color.argb(alpha, Color.red(cor), Color.green(cor), Color.blue(cor));
    }

    /** Extrai cores do wallpaper sem permissão nova; fallback elegante. */
    private boolean atualizarPaletaWallpaper() {
        int primaria = Color.parseColor("#6D4A63");
        int secundaria = Color.parseColor("#FFD9A8");
        int terciaria = Color.parseColor("#26324A");
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                WallpaperColors cores = wm == null ? null
                        : wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (cores != null) {
                    primaria = cores.getPrimaryColor().toArgb();
                    if (cores.getSecondaryColor() != null) {
                        secundaria = cores.getSecondaryColor().toArgb();
                    } else {
                        secundaria = misturar(primaria, Color.WHITE, 0.55f);
                    }
                    if (cores.getTertiaryColor() != null) {
                        terciaria = cores.getTertiaryColor().toArgb();
                    } else {
                        terciaria = misturar(primaria, Color.BLACK, 0.45f);
                    }
                }
            }
        } catch (Exception ignored) { }

        int assinatura = primaria * 31 + secundaria * 17 + terciaria;
        if (assinatura == assinaturaPaleta) return false;
        assinaturaPaleta = assinatura;

        boolean fundoClaro = luminancia(primaria) > 165;
        if (fundoClaro) {
            corTexto = misturar(terciaria, Color.BLACK, 0.72f);
            corTextoFraco = comAlpha(corTexto, 175);
            corCaixa = Color.argb(112, 255, 255, 255);
            corBorda = Color.argb(62, Color.red(corTexto),
                    Color.green(corTexto), Color.blue(corTexto));
            corAcento = misturar(secundaria, Color.BLACK, 0.38f);
            if (Math.abs(luminancia(corAcento) - luminancia(primaria)) < 55) {
                corAcento = misturar(primaria, Color.BLACK, 0.55f);
            }
            corTextoAcento = Color.WHITE;
        } else {
            corTexto = Color.parseColor("#FFF8EF");
            corTextoFraco = Color.argb(190, 255, 248, 239);
            corCaixa = Color.argb(42, 255, 248, 239);
            corBorda = Color.argb(58, 255, 248, 239);
            corAcento = misturar(secundaria, Color.WHITE, 0.38f);
            if (luminancia(corAcento) < 125) {
                corAcento = misturar(primaria, Color.WHITE, 0.68f);
            }
            corTextoAcento = misturar(terciaria, Color.BLACK, 0.55f);
        }
        return true;
    }

    private void aplicarPaleta() {
        for (View caixa : caixas) caixa.setBackground(fundoQuadrado());
        for (TextView texto : textosPrincipais) texto.setTextColor(corTexto);
        for (TextView texto : textosFracos) texto.setTextColor(corTextoFraco);
        for (TextView texto : textosAcento) texto.setTextColor(corAcento);
        if (campo != null) {
            campo.setTextColor(corTexto);
            campo.setHintTextColor(corTextoFraco);
        }
        atualizarFundoBotaoPlayer();
        if (wifiIcon != null) wifiIcon.invalidate();
        if (bateriaIcon != null) bateriaIcon.invalidate();
        ultimoDia = -1;
        atualizarRelogio();
        desenharHistorico();
        desenharSaida();
    }

    private void atualizarFundoBotaoPlayer() {
        if (playerBotao == null) return;
        GradientDrawable fundo = new GradientDrawable();
        fundo.setShape(GradientDrawable.OVAL);
        fundo.setColor(Color.TRANSPARENT);
        fundo.setStroke(Math.max(1, dp(1)), corBorda);
        playerBotao.setBackground(fundo);
        playerBotao.setTextColor(corTexto);
    }

    // ------------------------------------------------------------------ player

    private boolean musicaAtiva() {
        try {
            AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            return audio != null && audio.isMusicActive();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void atualizarPlayer() {
        if (playerTitulo == null || playerBotao == null) return;
        boolean tocando = musicaAtiva();
        playerTitulo.setText(tocando ? "♪ tocando agora" : "♪ nada tocando");
        playerBotao.setText(tocando ? "⏸" : "▶");
    }

    private void tocarPlayer() {
        try {
            AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) {
                imprimir("♪ nada tocando.", CINZA);
                return;
            }
            long agora = android.os.SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(
                    agora, agora, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(
                    agora, agora, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            handler.postDelayed(this::atualizarPlayer, 350);
            handler.postDelayed(this::atualizarPlayer, 900);
        } catch (Exception e) {
            imprimir("não consegui pausar/retomar.", CINZA);
        }
    }

    private void atualizarPlayerVisibilidade() {
        if (playerView == null) return;
        boolean mostrar = !tecladoAberto && !listaVisivel
                && !notaVisivel && !leituraVisivel;
        playerView.setVisibility(mostrar ? View.VISIBLE : View.GONE);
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
            atualizarPlayer();
            handler.postDelayed(this, 5000);
        }
    };

    private void atualizarRelogio() {
        Calendar agora = Calendar.getInstance();
        relogio.setText(new SimpleDateFormat("HH:mm", PT).format(agora.getTime()));
        if (agora.get(Calendar.DAY_OF_YEAR) != ultimoDia) {
            ultimoDia = agora.get(Calendar.DAY_OF_YEAR);
            mesAno.setText(new SimpleDateFormat(
                    "EEEE, dd 'de' MMMM", PT).format(agora.getTime()));
            montarSemana(agora);
        }
    }

    private void montarSemana(Calendar hoje) {
        semana.removeAllViews();
        String[] letras = {"d", "s", "t", "q", "q", "s", "s"};
        int hojeSemana = hoje.get(Calendar.DAY_OF_WEEK); // domingo=1
        for (int i = 0; i < 7; i++) {
            TextView dia = new TextView(this);
            dia.setText(letras[i]);
            dia.setTextSize(13);
            dia.setGravity(Gravity.CENTER);
            dia.setPadding(0, dp(8), 0, dp(8));
            GradientDrawable fundo = new GradientDrawable();
            fundo.setCornerRadius(dp(10));
            if (i + 1 == hojeSemana) {
                fundo.setColor(corAcento);
                fundo.setStroke(Math.max(1, dp(1)), corAcento);
                dia.setTextColor(corTextoAcento);
                dia.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                fundo.setColor(Color.TRANSPARENT);
                fundo.setStroke(Math.max(1, dp(1)), corBorda);
                dia.setTextColor(corTextoFraco);
            }
            dia.setBackground(fundo);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(7);
            semana.addView(dia, lp);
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
            if (carregandoTexto != null) {
                carregandoTexto.setVisibility(
                        carregando ? View.VISIBLE : View.INVISIBLE);
            }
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
        if (gatinha != null) gatinha.reagir();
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
        String primeiraPalavra = consulta.split("\\s+", 2)[0];
        if (!consulta.equals("limpar") && !consulta.equals("limpa")
                && !consulta.equals("clear") && !consulta.equals("cls")) {
            if (primeiraPalavra.equals("nota") || primeiraPalavra.equals("ler")
                    || primeiraPalavra.equals("leitura")) {
                registrarHistorico(primeiraPalavra);
            } else {
                registrarHistorico(comando);
            }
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

        String argumento = "";
        int espaco = comando.indexOf(' ');
        if (espaco >= 0) argumento = comando.substring(espaco + 1).trim();
        if (primeiraPalavra.equals("nota")) {
            abrirNota(argumento);
            return;
        }
        if (primeiraPalavra.equals("ler") || primeiraPalavra.equals("leitura")) {
            abrirLeitura(argumento);
            return;
        }

        switch (consulta) {
            case "ajuda":
            case "help":
            case "?":
                imprimir("whatsapp · lichess · camera · spotify", CINZA);
                imprimir("apps (toca pra abrir) · exportar · config", CINZA);
                imprimir("nota · ler · hora · data · bateria", CINZA);
                imprimir("limpar · miau · segurar recente apaga", CINZA);
                return;
            case "limpar":
            case "limpa":
            case "clear":
            case "cls":
                historico.clear();
                salvarHistorico();
                desenharHistorico();
                saida.clear();
                if (gatinha != null) gatinha.reagir();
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
            case "data":
                imprimir(new SimpleDateFormat("EEEE, dd 'de' MMMM 'de' yyyy", PT)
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
        fundo.setColor(corCaixa);
        fundo.setCornerRadius(dp(14));
        fundo.setStroke(Math.max(1, dp(1)), corBorda);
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
        botao.setTextColor(corTexto);
        textosPrincipais.add(botao);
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
        atualizarPlayerVisibilidade();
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
            linha.setTextColor(corTexto);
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
                divisor.setBackgroundColor(corBorda);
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
        atualizarPlayerVisibilidade();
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
            botao.setTextColor(corTextoFraco);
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
        boolean mostrar = !tecladoAberto && !listaVisivel && !notaVisivel
                && !leituraVisivel;
        historicoView.setVisibility(mostrar ? View.VISIBLE : View.GONE);
    }

    private void desenharHistorico() {
        if (historicoView == null) return;
        historicoView.removeAllViews();
        if (historico.isEmpty()) {
            TextView vazio = new TextView(this);
            vazio.setText("↺  recentes");
            vazio.setTextColor(corTextoFraco);
            vazio.setTextSize(14);
            vazio.setPadding(dp(2), dp(5), dp(2), dp(5));
            historicoView.addView(vazio);
        }
        for (String item : historico) {
            final String comando = item;
            String simbolo = "↺";
            String chave = normalizar(item);
            if (chave.equals("nota")) simbolo = "✎";
            else if (chave.equals("ler") || chave.equals("leitura")) simbolo = "☰";
            TextView linha = new TextView(this);
            linha.setText(simbolo + "  " + item);
            linha.setTextColor(corTextoFraco);
            linha.setTextSize(14);
            linha.setSingleLine(true);
            linha.setEllipsize(TextUtils.TruncateAt.END);
            linha.setGravity(Gravity.CENTER_VERTICAL);
            linha.setPadding(dp(2), dp(5), dp(2), dp(5));
            linha.setMinHeight(dp(38));
            linha.setClickable(true);
            linha.setFocusable(true);
            linha.setContentDescription("Repetir " + item
                    + ". Toque longo apaga só este item.");
            linha.setOnClickListener(v -> executar(comando));
            linha.setOnLongClickListener(v -> {
                historico.remove(comando);
                salvarHistorico();
                desenharHistorico();
                imprimir("apaguei \"" + comando + "\" dos recentes.", CINZA);
                return true;
            });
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
            int cor = linha.cor == BRANCO ? corTexto
                    : linha.cor == VERDE ? corAcento : corTextoFraco;
            sb.setSpan(new ForegroundColorSpan(cor), inicio, sb.length(),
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

        void reagir() {
            estado = SENTA;
            tEstado = Math.max(tEstado, 1.6f);
            tCoracao = Math.max(tCoracao, 1.2f);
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
            paint.setColor(ligado ? corTexto : comAlpha(corTexto, 90));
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
            paint.setStrokeWidth(dp(1.5f));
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
            paint.setColor(corTexto);
            paint.setStyle(Paint.Style.FILL);
            // terminal em cima: bateria em pé
            canvas.drawRoundRect(w * 0.32f, 0, w * 0.68f, dp(3),
                    dp(1), dp(1), paint);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRoundRect(dp(1), dp(3), w - dp(1), h - dp(1),
                    dp(4), dp(4), paint);
            if (nivel >= 0) {
                float alturaUtil = h - dp(7);
                float alturaNivel = alturaUtil * Math.max(0, Math.min(100, nivel)) / 100f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(corAcento);
                canvas.drawRoundRect(dp(3), h - dp(3) - alturaNivel,
                        w - dp(3), h - dp(3), dp(2), dp(2), paint);
            }
        }
    }
}
