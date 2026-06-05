package org.example.compiladorc;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.scene.text.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.util.*;

public class MainController implements Initializable {

    // FXML Referencias
    @FXML private TextArea editorCodigo;
    @FXML private TextArea areaErrores;
    @FXML private TableView<TablaSimbolos.EntradaTablaVista> tablaSimbolosView;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, String>  colLexema;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, String>  colTipo;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, Integer> colLinea;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, Integer> colColumna;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, Integer> colHash;
    @FXML private TableColumn<TablaSimbolos.EntradaTablaVista, String>  colColision;
    @FXML private Label statusBar;
    @FXML private Label contadorTokens;
    @FXML private Label contadorErrores;
    @FXML private TextFlow editorResaltado;
    @FXML private ScrollPane scrollResaltado;
    @FXML private StackPane editorStack;

    // Estado interno
    private TablaSimbolos tablaSimbolos;
    private static final String RUTA_TABLA =
            System.getProperty("user.home") + File.separator + "tabla_simbolos.dat";

    // Colores de resaltado
    private static final String COLOR_RESERVADA     = "#569CD6";
    private static final String COLOR_ENTERO        = "#B5CEA8";
    private static final String COLOR_DECIMAL       = "#B5CEA8";
    private static final String COLOR_CADENA        = "#CE9178";
    private static final String COLOR_CARACTER      = "#CE9178";
    private static final String COLOR_OPERADOR      = "#D4D4D4";
    private static final String COLOR_ERROR         = "#F44747";
    private static final String COLOR_IDENTIFICADOR = "#9CDCFE";
    private static final String COLOR_DEFAULT       = "#D4D4D4";

    private static final String FONT_STYLE =
            "-fx-font-family: 'JetBrains Mono', 'Courier New', monospace; -fx-font-size: 14px;";

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabla();
        inicializarTablaSimbolos();
        configurarEditorListener();
        setStatus("Listo — NovLang IDE");
        Platform.runLater(this::configurarEditorOverlay);
    }

    // ── Configuración ────────────────────────────────────────────

    private void configurarTabla() {
        colLexema .setCellValueFactory(new PropertyValueFactory<>("lexema"));
        colTipo   .setCellValueFactory(new PropertyValueFactory<>("tipo"));
        colLinea  .setCellValueFactory(new PropertyValueFactory<>("linea"));
        colColumna.setCellValueFactory(new PropertyValueFactory<>("columna"));
        colHash   .setCellValueFactory(new PropertyValueFactory<>("slotHash"));
        colColision.setCellValueFactory(new PropertyValueFactory<>("colision"));

        // Colorear filas con colisión
        tablaSimbolosView.setRowFactory(tv -> new TableRow<TablaSimbolos.EntradaTablaVista>() {
            @Override
            protected void updateItem(TablaSimbolos.EntradaTablaVista item, boolean empty) {
                super.updateItem(item, empty);
                if (item == null || empty) {
                    setStyle("");
                } else if (!item.getColision().isEmpty()) {
                    setStyle("-fx-background-color: #3B1A1A;"); // tinte rojo para colisiones
                } else {
                    setStyle("");
                }
            }
        });

        tablaSimbolosView.setPlaceholder(new Label("Tabla vacía — compile para llenar"));
    }

    private void inicializarTablaSimbolos() {
        tablaSimbolos = new TablaSimbolos(RUTA_TABLA);
        try {
            tablaSimbolos.abrir();
            setStatus("Tabla de símbolos abierta: " + RUTA_TABLA);
        } catch (IOException e) {
            mostrarError("No se pudo abrir la tabla de símbolos: " + e.getMessage());
        }
    }

    private void configurarEditorOverlay() {
        if (editorResaltado == null || scrollResaltado == null) return;

        editorCodigo.setStyle(
                "-fx-control-inner-background: transparent;" +
                        "-fx-background-color: transparent;" +
                        "-fx-text-fill: transparent;" +
                        "-fx-prompt-text-fill: #4B5563;" +
                        "-fx-highlight-fill: rgba(29,78,216,0.45);" +
                        "-fx-highlight-text-fill: transparent;" +
                        "-fx-font-family: 'JetBrains Mono', 'Courier New', monospace;" +
                        "-fx-font-size: 14px;" +
                        "-fx-padding: 12 12 12 12;"
        );

        scrollResaltado.setStyle("-fx-background-color: #0D1117; -fx-background: #0D1117;");
        scrollResaltado.setFitToWidth(true);
        scrollResaltado.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollResaltado.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollResaltado.setPannable(false);
        editorResaltado.setStyle("-fx-background-color: #0D1117; -fx-padding: 12 12 12 12;");
        editorResaltado.setLineSpacing(2);

        Platform.runLater(() -> {
            ScrollPane interno = (ScrollPane) editorCodigo.lookup(".scroll-pane");
            if (interno != null) {
                interno.vvalueProperty().addListener((obs, o, n) ->
                        scrollResaltado.setVvalue(n.doubleValue()));
                interno.hvalueProperty().addListener((obs, o, n) ->
                        scrollResaltado.setHvalue(n.doubleValue()));
            }
            javafx.scene.Node caret = editorCodigo.lookup(".caret");
            if (caret != null) caret.setStyle("-fx-stroke: white; -fx-fill: white;");
        });
    }

    private void configurarEditorListener() {
        editorCodigo.textProperty().addListener((obs, viejo, nuevo) ->
                resaltarSintaxis(nuevo));
    }

    // ── Acciones del menú / botones ──────────────────────────────

    @FXML
    public void accionCargarArchivo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Cargar archivo de código NovLang");
        fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Archivos NovLang", "*.nov", "*.novlang"),
                new FileChooser.ExtensionFilter("Archivos de texto", "*.txt"),
                new FileChooser.ExtensionFilter("Todos los archivos", "*.*")
        );
        Stage stage = (Stage) editorCodigo.getScene().getWindow();
        File archivo = fc.showOpenDialog(stage);
        if (archivo != null) {
            try {
                String contenido = new String(Files.readAllBytes(archivo.toPath()));
                editorCodigo.setText(contenido);
                setStatus("Archivo cargado: " + archivo.getName());
            } catch (IOException e) {
                mostrarError("Error al cargar archivo: " + e.getMessage());
            }
        }
    }

    @FXML
    public void accionGuardarArchivo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Guardar código NovLang");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Archivos NovLang", "*.nov"));
        Stage stage = (Stage) editorCodigo.getScene().getWindow();
        File archivo = fc.showSaveDialog(stage);
        if (archivo != null) {
            try {
                Files.write(archivo.toPath(), editorCodigo.getText().getBytes());
                setStatus("Archivo guardado: " + archivo.getName());
            } catch (IOException e) {
                mostrarError("Error al guardar: " + e.getMessage());
            }
        }
    }

    @FXML
    public void accionNuevo() {
        editorCodigo.clear();
        areaErrores.clear();
        tablaSimbolosView.getItems().clear();
        setStatus("Nuevo archivo");
        contadorTokens.setText("Tokens: 0");
        contadorErrores.setText("Errores: 0");
    }

    @FXML
    public void accionCompilar() {
        String codigo = editorCodigo.getText();
        if (codigo == null || codigo.trim().isEmpty()) {
            mostrarError("No hay código para compilar.");
            return;
        }

        areaErrores.clear();
        tablaSimbolosView.getItems().clear();

        try {
            tablaSimbolos.limpiar();
        } catch (IOException e) {
            appendError("Advertencia: no se pudo limpiar la tabla: " + e.getMessage());
        }

        // ── 1. ANÁLISIS LÉXICO ────────────────────────────────────
        AnalizadorLexico lexer = new AnalizadorLexico(codigo);
        lexer.analizar();

        List<Token>  tokens  = lexer.getTokens();
        List<String> errores = lexer.getErrores();

        // ── 2. CARGAR PALABRAS RESERVADAS (con HASH) ──────────────
        cargarPalabrasReservadas();

        // ── 3. INSERTAR TOKENS EN TABLA DE SÍMBOLOS (con HASH) ───
        StringBuilder infoHash = new StringBuilder();
        for (Token t : tokens) {
            if (t.getTipo() == TipoToken.IDENTIFICADOR ||
                    t.getTipo() == TipoToken.ENTERO        ||
                    t.getTipo() == TipoToken.DECIMAL       ||
                    t.getTipo() == TipoToken.CADENA        ||
                    t.getTipo() == TipoToken.CARACTER) {
                try {
                    int slot = tablaSimbolos.insertar(
                            t.getLexema(), t.getTipo(), t.getLinea(), t.getColumna());
                    int hash = TablaSimbolos.calcularHash(t.getLexema());
                    infoHash.append(String.format("  hash('%s') = %d → slot %s%n",
                            t.getLexema(), hash,
                            slot == -1 ? "OVERFLOW (colisión)" : String.valueOf(slot)));
                } catch (IOException e) {
                    appendError("Error al escribir en tabla: " + e.getMessage());
                }
            }
        }

        // ── 4. ANÁLISIS SINTÁCTICO ────────────────────────────────
        AnalizadorSintactico parser = new AnalizadorSintactico(tokens);
        parser.analizar();
        List<String> erroresSint = parser.getErroresSintacticos();

        // ── 5. REPORTAR ERRORES ───────────────────────────────────
        StringBuilder reporte = new StringBuilder();

        // Errores léxicos
        if (!errores.isEmpty()) {
            reporte.append("══ ERRORES LÉXICOS ══\n");
            for (String err : errores) reporte.append(err).append("\n");
            reporte.append("\n");
        }

        // Errores sintácticos
        if (!erroresSint.isEmpty()) {
            reporte.append("══ ERRORES SINTÁCTICOS ══\n");
            for (String err : erroresSint) reporte.append(err).append("\n");
            reporte.append("\n");
        }

        // Info HASH
        int totalColisiones = tablaSimbolos.getTotalColisiones();
        reporte.append("══ TABLA HASH (Polynomial Rolling Hash, p=31, m=251) ══\n");
        reporte.append(infoHash);
        reporte.append(String.format("%nColisiones detectadas: %d%n", totalColisiones));

        if (errores.isEmpty() && erroresSint.isEmpty()) {
            reporte.insert(0, "✓ Compilación completada sin errores.\n\n");
        }

        areaErrores.setText(reporte.toString());

        // ── 6. POBLAR LA TABLA EN UI ──────────────────────────────
        for (TablaSimbolos.EntradaTablaVista ev : tablaSimbolos.getEntradasVista()) {
            tablaSimbolosView.getItems().add(ev);
        }

        int numTokens  = (int) tokens.stream().filter(t -> t.getTipo() != TipoToken.EOF).count();
        int numErrores = errores.size() + erroresSint.size();
        contadorTokens.setText("Tokens: " + numTokens);
        contadorErrores.setText("Errores: " + numErrores);
        setStatus(numErrores == 0
                ? "✓ Compilado — " + numTokens + " tokens | Hash colisiones: " + totalColisiones
                : "⚠ Compilado con " + numErrores + " error(es) | Colisiones: " + totalColisiones);

        resaltarSintaxis(codigo);
    }

    @FXML
    public void accionSalir() {
        tablaSimbolos.cerrar();
        Platform.exit();
    }

    @FXML
    public void accionAcercaDe() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Acerca de NovLang IDE");
        alert.setHeaderText("NovLang IDE v2.0 — Compilador");
        alert.setContentText(
                "Lenguaje: NovLang\n" +
                        "Palabras reservadas: 20\n\n" +
                        "AFD Identificadores:\n" +
                        "  δ(q0, letra|_) = q1\n" +
                        "  δ(q1, letra|dígito|_) = q1  [F={q1}]\n\n" +
                        "AFD Números:\n" +
                        "  δ(q0,dígito)=q1  δ(q1,'.')=q2\n" +
                        "  δ(q2,dígito)=q3  [F={q1,q3}]\n\n" +
                        "Tabla de símbolos: RandomAccessFile\n" +
                        "  Hash: Polynomial Rolling (p=31, m=251)\n" +
                        "  Colisiones: encadenamiento (listas)\n" +
                        "  Tamaño de registro: " + TablaSimbolos.TAM_REGISTRO + " bytes\n\n" +
                        "Análisis sintáctico: descendente recursivo LL(1)\n" +
                        "Ruta tabla: " + RUTA_TABLA);
        alert.showAndWait();
    }

    // ── Lógica interna ───────────────────────────────────────────

    private void cargarPalabrasReservadas() {
        for (String pr : AnalizadorLexico.getPalabrasReservadas()) {
            try {
                tablaSimbolos.insertar(pr, TipoToken.RESERVADA, 0, 0);
            } catch (IOException e) {
                appendError("Error al cargar palabra reservada '" + pr + "': " + e.getMessage());
            }
        }
    }

    // ── Resaltado de sintaxis ────────────────────────────────────

    private void resaltarSintaxis(String texto) {
        if (editorResaltado == null || texto == null) return;
        editorResaltado.getChildren().clear();
        if (texto.isEmpty()) return;

        int[] offsetLinea = construirMapaOffsets(texto);

        AnalizadorLexico lexer = new AnalizadorLexico(texto);
        lexer.analizar();

        int cursor = 0;

        for (Token tok : lexer.getTokens()) {
            if (tok.getTipo() == TipoToken.EOF) break;

            int lineaIdx = tok.getLinea() - 1;
            if (lineaIdx < 0 || lineaIdx >= offsetLinea.length) continue;

            int offsetAbs = offsetLinea[lineaIdx] + (tok.getColumna() - 1);
            if (offsetAbs < cursor || offsetAbs >= texto.length()) continue;

            int longitud = calcularLongitudReal(texto, tok, offsetAbs);
            if (longitud <= 0) continue;
            if (offsetAbs + longitud > texto.length())
                longitud = texto.length() - offsetAbs;

            if (offsetAbs > cursor)
                editorResaltado.getChildren().add(
                        crearTexto(texto.substring(cursor, offsetAbs), COLOR_DEFAULT));

            editorResaltado.getChildren().add(
                    crearTexto(texto.substring(offsetAbs, offsetAbs + longitud),
                            obtenerColor(tok.getTipo())));

            cursor = offsetAbs + longitud;
        }

        if (cursor < texto.length())
            editorResaltado.getChildren().add(
                    crearTexto(texto.substring(cursor), COLOR_DEFAULT));
    }

    private int[] construirMapaOffsets(String texto) {
        int numLineas = 1;
        for (int i = 0; i < texto.length(); i++)
            if (texto.charAt(i) == '\n') numLineas++;

        int[] offsets = new int[numLineas];
        offsets[0] = 0;
        int linea = 1;
        for (int i = 0; i < texto.length() && linea < numLineas; i++)
            if (texto.charAt(i) == '\n') offsets[linea++] = i + 1;

        return offsets;
    }

    private int calcularLongitudReal(String texto, Token tok, int offset) {
        if (tok.getTipo() == TipoToken.CADENA) {
            if (offset >= texto.length() || texto.charAt(offset) != '"')
                return tok.getLexema().length();
            int fin = offset + 1;
            while (fin < texto.length() && texto.charAt(fin) != '"' && texto.charAt(fin) != '\n') {
                if (texto.charAt(fin) == '\\') fin++;
                fin++;
            }
            if (fin < texto.length() && texto.charAt(fin) == '"') fin++;
            return fin - offset;
        }
        if (tok.getTipo() == TipoToken.CARACTER) {
            if (offset >= texto.length() || texto.charAt(offset) != '\'')
                return tok.getLexema().length();
            int fin = offset + 1;
            if (fin < texto.length() && texto.charAt(fin) == '\\') fin++;
            if (fin < texto.length()) fin++;
            if (fin < texto.length() && texto.charAt(fin) == '\'') fin++;
            return fin - offset;
        }
        return tok.getLexema().length();
    }

    private Text crearTexto(String contenido, String color) {
        Text t = new Text(contenido);
        t.setStyle("-fx-fill: " + color + "; " + FONT_STYLE);
        return t;
    }

    private String obtenerColor(TipoToken tipo) {
        switch (tipo) {
            case RESERVADA:            return COLOR_RESERVADA;
            case IDENTIFICADOR:        return COLOR_IDENTIFICADOR;
            case ENTERO:               return COLOR_ENTERO;
            case DECIMAL:              return COLOR_DECIMAL;
            case CADENA:               return COLOR_CADENA;
            case CARACTER:             return COLOR_CARACTER;
            case OPERADOR_ARITMETICO:
            case OPERADOR_RELACIONAL:
            case OPERADOR_LOGICO:
            case ASIGNACION:           return COLOR_OPERADOR;
            case ERROR:                return COLOR_ERROR;
            default:                   return COLOR_DEFAULT;
        }
    }

    // ── Helpers UI ───────────────────────────────────────────────

    private void setStatus(String msg) {
        if (statusBar != null) statusBar.setText(msg);
    }
    private void mostrarError(String msg) { appendError(msg); }
    private void appendError(String msg) {
        if (areaErrores != null) areaErrores.appendText(msg + "\n");
    }
}
