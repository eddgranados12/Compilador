package org.example.compiladorc;


import java.util.ArrayList;
import java.util.List;

/**
 * Analizador Léxico del lenguaje NovLang.
 *
 * Realiza tokenización manual sin el uso de expresiones regulares
 * ni librerías externas de análisis léxico.
 *
 * ─────────────────────────────────────────────────────────────────
 * PALABRAS RESERVADAS DE NovLang:
 *   entero, decimal, booleano, caracter, cadena,  ← tipos
 *   si, sino, mientras, para, hacer,              ← control
 *   retorna, funcion, vacio,                       ← funciones
 *   verdadero, falso,                              ← booleanos
 *   leer, mostrar,                                 ← I/O
 *   y, o, no                                       ← lógicos
 * ─────────────────────────────────────────────────────────────────
 */

public class AnalizadorLexico {
    // Palabras reservadas (sin librerías de hash, búsqueda lineal)
    private static final String[] PALABRAS_RESERVADAS = {
            "entero", "decimal", "booleano", "caracter", "cadena",
            "si", "sino", "mientras", "para", "hacer",
            "retorna", "funcion", "vacio",
            "verdadero", "falso",
            "leer", "mostrar",
            "y", "o", "no"
    };

    private final String fuente;
    private int pos;
    private int linea;
    private int columna;

    private final List<Token>  tokens  = new ArrayList<>();
    private final List<String> errores = new ArrayList<>();

    public AnalizadorLexico(String fuente) {
        this.fuente  = fuente;
        this.pos     = 0;
        this.linea   = 1;
        this.columna = 1;
    }

    // API pública

    public List<Token>  getTokens()  { return tokens; }
    public List<String> getErrores() { return errores; }

    /** Ejecuta el análisis léxico completo. */
    public void analizar() {
        tokens.clear();
        errores.clear();

        while (pos < fuente.length()) {
            saltarEspaciosYComentarios();
            if (pos >= fuente.length()) break;

            char c = actual();

            if (AFD.esLetra(c) || c == '_') {
                leerPalabraOIdentificador();
            } else if (AFD.esDigito(c)) {
                leerNumero();
            } else if (c == '"') {
                leerCadena();
            } else if (c == '\'') {
                leerCaracter();
            } else if (esOperadorODelimitador(c)) {
                leerOperadorODelimitador();
            } else {
                // Carácter no reconocido → error léxico
                errores.add(String.format("Error léxico en línea %d, col %d: carácter no reconocido '%c'", linea, columna, c));
                tokens.add(new Token(String.valueOf(c), TipoToken.ERROR, linea, columna));
                avanzar();
            }
        }
        tokens.add(new Token("EOF", TipoToken.EOF, linea, columna));
    }

    // Lectores de tokens

    private void leerPalabraOIdentificador() {
        int lineaInicio = linea;
        int colInicio   = columna;
        StringBuilder sb = new StringBuilder();

        while (pos < fuente.length() && (AFD.esLetra(actual()) || AFD.esDigito(actual()) || actual() == '_')) {
            sb.append(actual());
            avanzar();
        }

        String lexema = sb.toString();

        if (esReservada(lexema)) {
            tokens.add(new Token(lexema, TipoToken.RESERVADA, lineaInicio, colInicio));
        } else if (AFD.esIdentificador(lexema)) {
            tokens.add(new Token(lexema, TipoToken.IDENTIFICADOR, lineaInicio, colInicio));
        } else {
            errores.add(String.format("Error léxico en línea %d, col %d: identificador inválido '%s'", lineaInicio, colInicio, lexema));
            tokens.add(new Token(lexema, TipoToken.ERROR, lineaInicio, colInicio));
        }
    }

    private void leerNumero() {
        int lineaInicio = linea;
        int colInicio   = columna;
        StringBuilder sb = new StringBuilder();

        while (pos < fuente.length() && AFD.esDigito(actual())) {
            sb.append(actual());
            avanzar();
        }

        // Posible decimal
        if (pos < fuente.length() && actual() == '.' && pos + 1 < fuente.length() && AFD.esDigito(fuente.charAt(pos + 1))) {
            sb.append('.');
            avanzar();
            while (pos < fuente.length() && AFD.esDigito(actual())) {
                sb.append(actual());
                avanzar();
            }
        }

        String lexema = sb.toString();
        AFD.ResultadoNumero res = AFD.clasificarNumero(lexema);

        if (res == AFD.ResultadoNumero.ENTERO) {
            tokens.add(new Token(lexema, TipoToken.ENTERO, lineaInicio, colInicio));
        } else if (res == AFD.ResultadoNumero.DECIMAL) {
            tokens.add(new Token(lexema, TipoToken.DECIMAL, lineaInicio, colInicio));
        } else {
            errores.add(String.format("Error léxico en línea %d, col %d: número inválido '%s'", lineaInicio, colInicio, lexema));
            tokens.add(new Token(lexema, TipoToken.ERROR, lineaInicio, colInicio));
        }
    }

    private void leerCadena() {
        int lineaInicio = linea;
        int colInicio   = columna;
        StringBuilder sb = new StringBuilder();
        avanzar(); // consumir "

        while (pos < fuente.length() && actual() != '"' && actual() != '\n') {
            if (actual() == '\\') { // secuencias de escape simples
                sb.append(actual()); avanzar();
                if (pos < fuente.length()) { sb.append(actual()); avanzar(); }
            } else {
                sb.append(actual()); avanzar();
            }
        }

        if (pos >= fuente.length() || actual() == '\n') {
            errores.add(String.format("Error léxico en línea %d, col %d: cadena no cerrada", lineaInicio, colInicio));
            tokens.add(new Token(sb.toString(), TipoToken.ERROR, lineaInicio, colInicio));
        } else {
            avanzar(); // consumir "
            tokens.add(new Token(sb.toString(), TipoToken.CADENA, lineaInicio, colInicio));
        }
    }

    private void leerCaracter() {
        int lineaInicio = linea;
        int colInicio   = columna;
        avanzar(); // consumir '
        StringBuilder sb = new StringBuilder();

        if (pos < fuente.length() && actual() != '\'') {
            if (actual() == '\\') { sb.append(actual()); avanzar(); }
            if (pos < fuente.length()) { sb.append(actual()); avanzar(); }
        }

        if (pos < fuente.length() && actual() == '\'') {
            avanzar();
            tokens.add(new Token(sb.toString(), TipoToken.CARACTER, lineaInicio, colInicio));
        } else {
            errores.add(String.format("Error léxico en línea %d, col %d: carácter literal mal formado", lineaInicio, colInicio));
            tokens.add(new Token(sb.toString(), TipoToken.ERROR, lineaInicio, colInicio));
        }
    }

    private void leerOperadorODelimitador() {
        int lineaInicio = linea;
        int colInicio   = columna;
        char c = actual();
        avanzar();

        // Operadores de dos caracteres
        if (pos < fuente.length()) {
            char sig = actual();
            String doble = "" + c + sig;
            if (doble.equals("==") || doble.equals("!=") || doble.equals("<=") || doble.equals(">=") || doble.equals("&&") || doble.equals("||") || doble.equals("++") || doble.equals("--")) {
                avanzar();
                TipoToken tipo = doble.equals("&&") || doble.equals("||") ? TipoToken.OPERADOR_LOGICO : TipoToken.OPERADOR_RELACIONAL;
                if (doble.equals("++") || doble.equals("--")) tipo = TipoToken.OPERADOR_ARITMETICO;
                tokens.add(new Token(doble, tipo, lineaInicio, colInicio));
                return;
            }
        }

        // Operador simple
        String lexema = String.valueOf(c);
        TipoToken tipo;

        switch (c) {
            case '+': case '-': case '*': case '/': case '%':
                tipo = TipoToken.OPERADOR_ARITMETICO; break;
            case '<': case '>': case '!':
                tipo = TipoToken.OPERADOR_RELACIONAL; break;
            case '=':
                tipo = TipoToken.ASIGNACION; break;
            case '(': case ')': case '{': case '}': case '[': case ']':
                tipo = TipoToken.DELIMITADOR; break;
            case ',': case ';': case ':':
                tipo = TipoToken.PUNTUACION; break;
            default:
                tipo = TipoToken.ERROR;
                errores.add(String.format("Error léxico en línea %d, col %d: símbolo no reconocido '%c'", lineaInicio, colInicio, c));
        }
        tokens.add(new Token(lexema, tipo, lineaInicio, colInicio));
    }

    // Utilidades

    private void saltarEspaciosYComentarios() {
        while (pos < fuente.length()) {
            char c = actual();
            if (c == ' ' || c == '\t' || c == '\r') {
                avanzar();
            } else if (c == '\n') {
                linea++;
                columna = 0;
                avanzar();
            } else if (c == '/' && pos + 1 < fuente.length() && fuente.charAt(pos + 1) == '/') {
                // Comentario de línea
                while (pos < fuente.length() && actual() != '\n') avanzar();
            } else if (c == '/' && pos + 1 < fuente.length() && fuente.charAt(pos + 1) == '*') {
                // Comentario de bloque
                avanzar(); avanzar();
                while (pos + 1 < fuente.length() && !(actual() == '*' && fuente.charAt(pos + 1) == '/')) {
                    if (actual() == '\n') { linea++; columna = 0; }
                    avanzar();
                }
                if (pos + 1 < fuente.length()) { avanzar(); avanzar(); }
                else errores.add("Error léxico: comentario de bloque no cerrado");
            } else {
                break;
            }
        }
    }

    private char actual() { return fuente.charAt(pos); }

    private void avanzar() {
        pos++;
        columna++;
    }

    private boolean esReservada(String palabra) {
        for (String r : PALABRAS_RESERVADAS) {
            if (r.equals(palabra)) return true;
        }
        return false;
    }

    private boolean esOperadorODelimitador(char c) {
        String ops = "+-*/%=<>!&|(){},;:[]";
        return ops.indexOf(c) >= 0;
    }

    public static String[] getPalabrasReservadas() {
        return PALABRAS_RESERVADAS;
    }
}

