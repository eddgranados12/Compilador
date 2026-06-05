package org.example.compiladorc;

/**
 * Representa un token del análisis léxico.
 */

public class Token {
    private final String lexema;
    private final TipoToken tipo;
    private final int linea;
    private final int columna;

    public Token(String lexema, TipoToken tipo, int linea, int columna) {
        this.lexema = lexema;
        this.tipo = tipo;
        this.linea = linea;
        this.columna = columna;
    }

    public String getLexema()    { return lexema; }
    public TipoToken getTipo()   { return tipo; }
    public int getLinea()        { return linea; }
    public int getColumna()      { return columna; }

    @Override
    public String toString() {
        return String.format("Token{lexema='%s', tipo=%s, linea=%d, col=%d}",
                lexema, tipo, linea, columna);
    }
}