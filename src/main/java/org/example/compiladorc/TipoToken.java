package org.example.compiladorc;


/**
 * Tipos de tokens del lenguaje NovLang.
 * Definición: lenguaje imperativo con tipado estático.
 */
public enum TipoToken {
    // Palabras reservadas
    RESERVADA,
    // Identificadores (reconocidos por AFD)
    IDENTIFICADOR,
    // Números enteros (reconocidos por AFD)
    ENTERO,
    // Números decimales (reconocidos por AFD)
    DECIMAL,
    // Operadores aritméticos
    OPERADOR_ARITMETICO,
    // Operadores relacionales
    OPERADOR_RELACIONAL,
    // Operadores lógicos
    OPERADOR_LOGICO,
    // Operadores de asignación
    ASIGNACION,
    // Delimitadores: paréntesis, llaves, corchetes
    DELIMITADOR,
    // Signos de puntuación: coma, punto y coma, dos puntos
    PUNTUACION,
    // Cadenas de texto entre comillas
    CADENA,
    // Carácter literal
    CARACTER,
    // Token desconocido / error
    ERROR,
    // Fin de archivo
    EOF
}
