package org.example.compiladorc;

import java.util.ArrayList;
import java.util.List;

/**
 *
 * AnalizadorSintactico.java  —  Parser descendente recursivo
 *
 *
 * GRAMÁTICA LIBRE DE CONTEXTO DE NovLang (BNF)
 *
 *  <programa>       ::= <sentencia>*  EOF
 *
 *  <sentencia>      ::= <declaracion>
 *                     | <asignacion>
 *                     | <si>
 *                     | <mientras>
 *                     | <mostrar>
 *                     | <retorna>
 *                     | <bloque>
 *
 *  -- Declaraciones --
 *  <declaracion>    ::= <tipo> IDENTIFICADOR ('=' <expresion>)? ';'
 *  <tipo>           ::= 'entero' | 'decimal' | 'booleano'
 *                     | 'caracter' | 'cadena'
 *
 *  -- Asignaciones --
 *  <asignacion>     ::= IDENTIFICADOR '=' <expresion> ';'
 *
 *  -- Estructura de decisión --
 *  <si>             ::= 'si' '(' <expresion> ')' <bloque>
 *                       ('sino' <bloque>)?
 *
 *  -- Estructura de repetición (mientras) --
 *  <mientras>       ::= 'mientras' '(' <expresion> ')' <bloque>
 *
 *  -- I/O --
 *  <mostrar>        ::= 'mostrar' '(' <expresion> ')' ';'
 *
 *  -- Retorno --
 *  <retorna>        ::= 'retorna' <expresion> ';'
 *
 *  -- Bloque --
 *  <bloque>         ::= '{' <sentencia>* '}'
 *
 *  -- Expresiones --
 *  <expresion>      ::= <expresionOr>
 *  <expresionOr>    ::= <expresionAnd> ('||' | 'o'  <expresionAnd>)*
 *  <expresionAnd>   ::= <expresionIgualdad> ('&&' | 'y'  <expresionIgualdad>)*
 *  <expresionIgualdad> ::= <expresionRelacional> (('=='|'!=') <expresionRelacional>)*
 *  <expresionRelacional> ::= <expresionAditiva>  (('<'|'>'|'<='|'>=') <expresionAditiva>)*
 *  <expresionAditiva>   ::= <expresionMulti>  (('+'|'-') <expresionMulti>)*
 *  <expresionMulti>     ::= <expresionUnaria> (('*'|'/'|'%') <expresionUnaria>)*
 *  <expresionUnaria>    ::= ('!'|'-')? <primario>
 *  <primario>       ::= ENTERO | DECIMAL | CADENA | CARACTER
 *                     | 'verdadero' | 'falso'
 *                     | IDENTIFICADOR
 *                     | '(' <expresion> ')'
 *
 */
public class AnalizadorSintactico {

    private final List<Token> tokens;
    private int pos;
    private final List<String> erroresSintacticos = new ArrayList<>();

    // Tipos que pueden iniciar una declaración
    private static final String[] TIPOS = {
            "entero", "decimal", "booleano", "caracter", "cadena"
    };


    public AnalizadorSintactico(List<Token> tokens) {
        this.tokens = tokens;
        this.pos    = 0;
    }

    public List<String> getErroresSintacticos() { return erroresSintacticos; }

    /** Inicia el análisis. Retorna true si no hubo errores. */
    public boolean analizar() {
        parsePrograma();
        return erroresSintacticos.isEmpty();
    }

    // ══════════════════════════════════════════════════════════════
    //  Reglas de la gramática
    // ══════════════════════════════════════════════════════════════

    // <programa> ::= <sentencia>* EOF
    private void parsePrograma() {
        while (!esFin()) {
            parseSentencia();
        }
    }

    // <sentencia> ::= <declaracion> | <asignacion> | <si> | <mientras>
    //               | <mostrar>    | <retorna>     | <bloque>
    private void parseSentencia() {
        Token tok = actual();

        if (tok.getTipo() == TipoToken.ERROR) {
            // Token de error léxico: reportar y avanzar
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: token inválido '%s'",
                            tok.getLinea(), tok.getColumna(), tok.getLexema()));
            avanzar();
            return;
        }

        if (esTipo(tok)) {
            parseDeclaracion();
        } else if (esReservada(tok, "si")) {
            parseSi();
        } else if (esReservada(tok, "mientras")) {
            parseMientras();
        } else if (esReservada(tok, "mostrar")) {
            parseMostrar();
        } else if (esReservada(tok, "retorna")) {
            parseRetorna();
        } else if (esDelimitador(tok, "{")) {
            parseBloque();
        } else if (tok.getTipo() == TipoToken.IDENTIFICADOR) {
            // Podría ser asignación
            parseAsignacion();
        } else {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: sentencia inesperada '%s'",
                            tok.getLinea(), tok.getColumna(), tok.getLexema()));
            avanzar(); // recuperación: saltar token
        }
    }

    // <declaracion> ::= <tipo> IDENTIFICADOR ('=' <expresion>)? ';'
    private void parseDeclaracion() {
        Token tokTipo = consumir(TipoToken.RESERVADA); // el tipo ya fue verificado
        if (tokTipo == null) return;

        Token tokId = consumirTipo(TipoToken.IDENTIFICADOR,
                "Se esperaba un identificador después de '" + tokTipo.getLexema() + "'");
        if (tokId == null) { recuperarHasta(";"); return; }

        // Inicialización opcional
        if (esAsignacion(actual())) {
            avanzar(); // consumir '='
            parseExpresion();
        }

        consumirPuntuacion(";", "Se esperaba ';' al final de la declaración");
    }

    // <asignacion> ::= IDENTIFICADOR '=' <expresion> ';'
    private void parseAsignacion() {
        Token tokId = consumirTipo(TipoToken.IDENTIFICADOR, "Se esperaba identificador");
        if (tokId == null) { recuperarHasta(";"); return; }

        if (!esAsignacion(actual())) {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: se esperaba '=' en asignación",
                            actual().getLinea(), actual().getColumna()));
            recuperarHasta(";");
            return;
        }
        avanzar(); // consumir '='
        parseExpresion();
        consumirPuntuacion(";", "Se esperaba ';' al final de la asignación");
    }

    // <si> ::= 'si' '(' <expresion> ')' <bloque> ('sino' <bloque>)?
    private void parseSi() {
        consumirReservada("si");
        consumirDelimitador("(", "Se esperaba '(' después de 'si'");
        parseExpresion();
        consumirDelimitador(")", "Se esperaba ')' después de condición");
        parseBloque();

        if (esReservada(actual(), "sino")) {
            avanzar(); // consumir 'sino'
            parseBloque();
        }
    }

    // <mientras> ::= 'mientras' '(' <expresion> ')' <bloque>
    private void parseMientras() {
        consumirReservada("mientras");
        consumirDelimitador("(", "Se esperaba '(' después de 'mientras'");
        parseExpresion();
        consumirDelimitador(")", "Se esperaba ')' después de condición");
        parseBloque();
    }

    // <mostrar> ::= 'mostrar' '(' <expresion> ')' ';'
    private void parseMostrar() {
        consumirReservada("mostrar");
        consumirDelimitador("(", "Se esperaba '(' después de 'mostrar'");
        parseExpresion();
        consumirDelimitador(")", "Se esperaba ')' en llamada a 'mostrar'");
        consumirPuntuacion(";", "Se esperaba ';' después de 'mostrar(...)'");
    }

    // <retorna> ::= 'retorna' <expresion> ';'
    private void parseRetorna() {
        consumirReservada("retorna");
        parseExpresion();
        consumirPuntuacion(";", "Se esperaba ';' después de 'retorna'");
    }

    // <bloque> ::= '{' <sentencia>* '}'
    private void parseBloque() {
        if (!esDelimitador(actual(), "{")) {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: se esperaba '{'",
                            actual().getLinea(), actual().getColumna()));
            return;
        }
        avanzar(); // consumir '{'

        while (!esFin() && !esDelimitador(actual(), "}")) {
            parseSentencia();
        }

        if (esFin()) {
            erroresSintacticos.add("[Sint] Se esperaba '}' para cerrar el bloque");
        } else {
            avanzar(); // consumir '}'
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  Reglas de expresiones (jerarquía de precedencia)
    // ══════════════════════════════════════════════════════════════

    // <expresion> ::= <expresionOr>
    private void parseExpresion() {
        parseExpresionOr();
    }

    // <expresionOr> ::= <expresionAnd> ('||' | 'o' <expresionAnd>)*
    private void parseExpresionOr() {
        parseExpresionAnd();
        while (!esFin() && (actual().getLexema().equals("||") || esReservada(actual(), "o"))) {
            avanzar();
            parseExpresionAnd();
        }
    }

    // <expresionAnd> ::= <expresionIgualdad> ('&&' | 'y' <expresionIgualdad>)*
    private void parseExpresionAnd() {
        parseExpresionIgualdad();
        while (!esFin() && (actual().getLexema().equals("&&") || esReservada(actual(), "y"))) {
            avanzar();
            parseExpresionIgualdad();
        }
    }

    // <expresionIgualdad> ::= <expresionRelacional> (('=='|'!=') <expresionRelacional>)*
    private void parseExpresionIgualdad() {
        parseExpresionRelacional();
        while (!esFin() && (actual().getLexema().equals("==") || actual().getLexema().equals("!="))) {
            avanzar();
            parseExpresionRelacional();
        }
    }

    // <expresionRelacional> ::= <expresionAditiva> (('<'|'>'|'<='|'>=') <expresionAditiva>)*
    private void parseExpresionRelacional() {
        parseExpresionAditiva();
        while (!esFin() && esRelacional(actual())) {
            avanzar();
            parseExpresionAditiva();
        }
    }

    // <expresionAditiva> ::= <expresionMulti> (('+'|'-') <expresionMulti>)*
    private void parseExpresionAditiva() {
        parseExpresionMulti();
        while (!esFin() && (actual().getLexema().equals("+") || actual().getLexema().equals("-"))) {
            avanzar();
            parseExpresionMulti();
        }
    }

    // <expresionMulti> ::= <expresionUnaria> (('*'|'/'|'%') <expresionUnaria>)*
    private void parseExpresionMulti() {
        parseExpresionUnaria();
        while (!esFin() && (actual().getLexema().equals("*") ||
                actual().getLexema().equals("/") ||
                actual().getLexema().equals("%"))) {
            avanzar();
            parseExpresionUnaria();
        }
    }

    // <expresionUnaria> ::= ('!' | '-' | 'no')? <primario>
    private void parseExpresionUnaria() {
        if (!esFin() && (actual().getLexema().equals("!") || actual().getLexema().equals("-")
                || esReservada(actual(), "no"))) {
            avanzar();
        }
        parsePrimario();
    }

    // <primario> ::= ENTERO | DECIMAL | CADENA | CARACTER | 'verdadero' | 'falso'
    //              | IDENTIFICADOR | '(' <expresion> ')'
    private void parsePrimario() {
        Token tok = actual();
        if (tok.getTipo() == TipoToken.ENTERO    ||
                tok.getTipo() == TipoToken.DECIMAL   ||
                tok.getTipo() == TipoToken.CADENA    ||
                tok.getTipo() == TipoToken.CARACTER  ||
                tok.getTipo() == TipoToken.IDENTIFICADOR) {
            avanzar();
        } else if (esReservada(tok, "verdadero") || esReservada(tok, "falso")) {
            avanzar();
        } else if (esDelimitador(tok, "(")) {
            avanzar();
            parseExpresion();
            consumirDelimitador(")", "Se esperaba ')' al cerrar expresión");
        } else {
            if (!esFin()) {
                erroresSintacticos.add(
                        String.format("[Sint] Línea %d, col %d: expresión inesperada '%s'",
                                tok.getLinea(), tok.getColumna(), tok.getLexema()));
                avanzar();
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  Helpers de consumo de tokens
    // ══════════════════════════════════════════════════════════════

    private Token actual() {
        if (pos < tokens.size()) return tokens.get(pos);
        return tokens.get(tokens.size() - 1); // EOF
    }

    private boolean esFin() {
        return actual().getTipo() == TipoToken.EOF;
    }

    private void avanzar() {
        if (pos < tokens.size() - 1) pos++;
    }

    private Token consumir(TipoToken tipo) {
        Token tok = actual();
        if (tok.getTipo() == tipo) { avanzar(); return tok; }
        return null;
    }

    private Token consumirTipo(TipoToken tipo, String mensajeError) {
        Token tok = actual();
        if (tok.getTipo() == tipo) { avanzar(); return tok; }
        erroresSintacticos.add(
                String.format("[Sint] Línea %d, col %d: %s (encontrado '%s')",
                        tok.getLinea(), tok.getColumna(), mensajeError, tok.getLexema()));
        return null;
    }

    private void consumirReservada(String lexema) {
        Token tok = actual();
        if (tok.getTipo() == TipoToken.RESERVADA && tok.getLexema().equals(lexema)) {
            avanzar();
        } else {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: se esperaba '%s' (encontrado '%s')",
                            tok.getLinea(), tok.getColumna(), lexema, tok.getLexema()));
        }
    }

    private void consumirDelimitador(String lexema, String mensajeError) {
        Token tok = actual();
        if (tok.getTipo() == TipoToken.DELIMITADOR && tok.getLexema().equals(lexema)) {
            avanzar();
        } else {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: %s (encontrado '%s')",
                            tok.getLinea(), tok.getColumna(), mensajeError, tok.getLexema()));
        }
    }

    private void consumirPuntuacion(String lexema, String mensajeError) {
        Token tok = actual();
        if (tok.getTipo() == TipoToken.PUNTUACION && tok.getLexema().equals(lexema)) {
            avanzar();
        } else {
            erroresSintacticos.add(
                    String.format("[Sint] Línea %d, col %d: %s (encontrado '%s')",
                            tok.getLinea(), tok.getColumna(), mensajeError, tok.getLexema()));
        }
    }

    /** Recuperación por pánico: avanza hasta encontrar el símbolo sincronizador. */
    private void recuperarHasta(String sincronizador) {
        while (!esFin()) {
            Token tok = actual();
            if (tok.getTipo() == TipoToken.PUNTUACION && tok.getLexema().equals(sincronizador)) {
                avanzar(); // consumir el sincronizador
                return;
            }
            avanzar();
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  Predicados auxiliares
    // ══════════════════════════════════════════════════════════════

    private boolean esTipo(Token tok) {
        if (tok.getTipo() != TipoToken.RESERVADA) return false;
        for (String t : TIPOS) if (t.equals(tok.getLexema())) return true;
        return false;
    }

    private boolean esReservada(Token tok, String lexema) {
        return tok.getTipo() == TipoToken.RESERVADA && tok.getLexema().equals(lexema);
    }

    private boolean esDelimitador(Token tok, String lexema) {
        return tok.getTipo() == TipoToken.DELIMITADOR && tok.getLexema().equals(lexema);
    }

    private boolean esAsignacion(Token tok) {
        return tok.getTipo() == TipoToken.ASIGNACION && tok.getLexema().equals("=");
    }

    private boolean esRelacional(Token tok) {
        if (tok.getTipo() != TipoToken.OPERADOR_RELACIONAL) return false;
        String l = tok.getLexema();
        return l.equals("<") || l.equals(">") || l.equals("<=") || l.equals(">=");
    }
}