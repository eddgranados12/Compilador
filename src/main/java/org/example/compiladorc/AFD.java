package org.example.compiladorc;

/**
 * ╔══════════════════════════════════════════════════════════════╗
 * ║  AFD.java  —  Autómatas Finitos Deterministas para NovLang  ║
 * ╚══════════════════════════════════════════════════════════════╝
 *
 * Los AFD están implementados como máquinas de estados explícitas
 * que procesan la cadena de entrada carácter a carácter usando un
 * switch de estados (δ: Q × Σ → Q).  El AnalizadorLexico los
 * invoca pasando la subcadena ya extraída; aquí solo se decide si
 * pertenece al lenguaje y a qué categoría.
 *
 * ─────────────────────────────────────────────────────────────────
 * AFD 1 — IDENTIFICADORES
 * ─────────────────────────────────────────────────────────────────
 * Σ  = {letra, dígito, '_', otro}
 * Q  = {q0, q1, qERR}
 * q0 = estado inicial
 * F  = {q1}
 *
 * Transiciones (δ):
 *   δ(q0, letra | '_') = q1
 *   δ(q0, otro)        = qERR
 *   δ(q1, letra | dígito | '_') = q1
 *   δ(q1, otro)        = qERR
 *
 * Restricciones adicionales:
 *   • Longitud mínima: 1 carácter
 *   • Longitud máxima: 64 caracteres
 *   • No puede coincidir con una palabra reservada (se verifica en AnalizadorLexico)
 *
 * ─────────────────────────────────────────────────────────────────
 * AFD 2 — NÚMEROS (enteros y decimales)
 * ─────────────────────────────────────────────────────────────────
 * Σ  = {dígito, '.', otro}
 * Q  = {q0, q1, q2, q3, qERR}
 * q0 = estado inicial
 * F  = {q1, q3}   (q1 → entero, q3 → decimal)
 *
 * Transiciones (δ):
 *   δ(q0, dígito) = q1
 *   δ(q0, otro)   = qERR
 *   δ(q1, dígito) = q1
 *   δ(q1, '.')    = q2
 *   δ(q1, otro)   = qERR
 *   δ(q2, dígito) = q3
 *   δ(q2, otro)   = qERR   (punto sin dígito siguiente → error)
 *   δ(q3, dígito) = q3
 *   δ(q3, otro)   = qERR
 * ─────────────────────────────────────────────────────────────────
 */
public class AFD {

    // ══════════════════════════════════════════════════════════════
    // ESTADOS COMPARTIDOS (usados en ambos AFD como constantes int)
    // ══════════════════════════════════════════════════════════════
    private static final int Q0   = 0;   // estado inicial
    private static final int Q1   = 1;   // aceptación (entero / id)
    private static final int Q2   = 2;   // intermedio (punto decimal)
    private static final int Q3   = 3;   // aceptación decimal
    private static final int QERR = -1;  // estado de rechazo

    // ══════════════════════════════════════════════════════════════
    //  AFD 1  —  IDENTIFICADORES
    // ══════════════════════════════════════════════════════════════

    /**
     * Ejecuta el AFD de identificadores sobre {@code cadena}.
     *
     * @param cadena subcadena ya extraída por el analizador léxico
     * @return {@code true} si la cadena es aceptada (estado final q1)
     */
    public static boolean esIdentificador(String cadena) {
        if (cadena == null || cadena.isEmpty() || cadena.length() > 64) return false;

        int estado = Q0;

        for (int i = 0; i < cadena.length(); i++) {
            char c = cadena.charAt(i);
            estado = transicionIdentificador(estado, c);
            if (estado == QERR) return false;
        }
        return estado == Q1;  // único estado de aceptación
    }

    /**
     * Función de transición δ del AFD de identificadores.
     * δ: {q0, q1, qERR} × Σ → {q0, q1, qERR}
     */
    private static int transicionIdentificador(int estado, char c) {
        switch (estado) {
            case Q0:
                if (esLetra(c) || c == '_') return Q1;
                return QERR;
            case Q1:
                if (esLetra(c) || esDigito(c) || c == '_') return Q1;
                return QERR;
            default:
                return QERR;
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  AFD 2  —  NÚMEROS
    // ══════════════════════════════════════════════════════════════

    /** Resultado del AFD de números. */
    public enum ResultadoNumero { ENTERO, DECIMAL, NO_NUMERO }

    /**
     * Ejecuta el AFD de números sobre {@code cadena}.
     *
     * Estados de aceptación:
     *   q1 → ENTERO
     *   q3 → DECIMAL
     *
     * @param cadena subcadena ya extraída por el analizador léxico
     * @return categoría del número reconocido, o NO_NUMERO
     */
    public static ResultadoNumero clasificarNumero(String cadena) {
        if (cadena == null || cadena.isEmpty()) return ResultadoNumero.NO_NUMERO;

        int estado = Q0;

        for (int i = 0; i < cadena.length(); i++) {
            char c = cadena.charAt(i);
            estado = transicionNumero(estado, c);
            if (estado == QERR) return ResultadoNumero.NO_NUMERO;
        }

        if (estado == Q1) return ResultadoNumero.ENTERO;
        if (estado == Q3) return ResultadoNumero.DECIMAL;
        return ResultadoNumero.NO_NUMERO;
    }

    /**
     * Función de transición δ del AFD de números.
     * δ: {q0, q1, q2, q3, qERR} × Σ → {q0, q1, q2, q3, qERR}
     */
    private static int transicionNumero(int estado, char c) {
        switch (estado) {
            case Q0:
                if (esDigito(c)) return Q1;
                return QERR;
            case Q1:
                if (esDigito(c)) return Q1;
                if (c == '.')    return Q2;
                return QERR;
            case Q2:
                // Después del punto se requiere al menos un dígito
                if (esDigito(c)) return Q3;
                return QERR;
            case Q3:
                if (esDigito(c)) return Q3;
                return QERR;
            default:
                return QERR;
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  Predicados de caracteres (parte del alfabeto Σ)
    // ══════════════════════════════════════════════════════════════

    /** Verdadero si {@code c} ∈ {a-z, A-Z}. */
    public static boolean esLetra(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /** Verdadero si {@code c} ∈ {0-9}. */
    public static boolean esDigito(char c) {
        return c >= '0' && c <= '9';
    }
}
