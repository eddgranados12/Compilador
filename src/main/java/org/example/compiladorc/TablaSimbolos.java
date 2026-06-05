package org.example.compiladorc;
import java.io.*;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 *
 * TablaSimbolos.java  —  Tabla de Símbolos con HASH
 *
 *
 * Implementación basada en HASHING con RandomAccessFile.
 *
 * ─────────────────────────────────────────────────────────────────
 * FUNCIÓN HASH  (Polynomial Rolling Hash)
 * ─────────────────────────────────────────────────────────────────
 * Se usa "Polynomial Rolling Hash" con primo p=31 y módulo m=TABLE_SIZE:
 *
 *   hash(s) = (s[0]·p^0 + s[1]·p^1 + … + s[n-1]·p^(n-1)) mod m
 *
 * Ventajas frente a sumas simples (djb2, suma de ASCII):
 *   • La posición de cada carácter importa → menos colisiones
 *   • Distribución casi uniforme para identificadores típicos
 *   • p=31 y m=primo grande minimizan agrupamientos
 *
 * ─────────────────────────────────────────────────────────────────
 * MANEJO DE COLISIONES  (Encadenamiento con listas enlazadas)
 * ─────────────────────────────────────────────────────────────────
 * Cada ranura del archivo almacena UN registro principal.
 * Si otra clave mapea a la misma ranura (colisión), se guarda en
 * una lista de desbordamiento en memoria (entradas de colisión),
 * y el archivo registra colisión=1 en ese slot.
 *
 * ─────────────────────────────────────────────────────────────────
 * FORMATO DEL REGISTRO en el archivo (tamaño fijo = 208 bytes)
 * ─────────────────────────────────────────────────────────────────
 *   lexema   : 64 bytes  (relleno con espacios)
 *   tipo     : 32 bytes  (relleno con espacios)
 *   linea    :  4 bytes  (int)
 *   columna  :  4 bytes  (int)
 *   ocupado  :  1 byte   (0=vacío, 1=ocupado)
 *   colision :  1 byte   (0=no, 1=hay colisión en este slot)
 *   relleno  :102 bytes  (padding para alineación y extensibilidad)
 *
 * Posición en archivo = hash(lexema) × TAM_REGISTRO
 * ─────────────────────────────────────────────────────────────────
 */
public class TablaSimbolos {

    // ── Constantes del archivo ────────────────────────────────────
    private static final int TAM_LEXEMA   = 64;
    private static final int TAM_TIPO     = 32;
    private static final int TAM_LINEA    = 4;
    private static final int TAM_COLUMNA  = 4;
    private static final int TAM_FLAGS    = 2;   // ocupado + colision
    private static final int TAM_PADDING  = 102;
    public  static final int TAM_REGISTRO =
            TAM_LEXEMA + TAM_TIPO + TAM_LINEA + TAM_COLUMNA + TAM_FLAGS + TAM_PADDING;
    // = 208 bytes

    // ── Parámetros del HASH ───────────────────────────────────────
    /** Tamaño de la tabla (número de ranuras en el archivo). Primo = menos colisiones. */
    public static final int TABLE_SIZE = 251;

    /** Base del Polynomial Rolling Hash. */
    private static final long HASH_BASE = 31L;

    // ── Estado interno ────────────────────────────────────────────
    private final String rutaArchivo;
    private RandomAccessFile raf;

    /** Entradas que sí ocupa su slot directo (orden de inserción). */
    private final List<EntradaTabla> entradas = new ArrayList<>();

    /** Listas de desbordamiento para cada slot (manejo de colisiones). */
    private final LinkedList<EntradaTabla>[] overflow;

    /** Contador de colisiones ocurridas durante la sesión. */
    private int totalColisiones = 0;

    @SuppressWarnings("unchecked")
    public TablaSimbolos(String rutaArchivo) {
        this.rutaArchivo = rutaArchivo;
        overflow = new LinkedList[TABLE_SIZE];
        for (int i = 0; i < TABLE_SIZE; i++) overflow[i] = new LinkedList<>();
    }

    // ══════════════════════════════════════════════════════════════
    //  API pública
    // ══════════════════════════════════════════════════════════════

    /** Abre (o crea) el archivo de acceso aleatorio e inicializa slots vacíos. */
    public void abrir() throws IOException {
        File f = new File(rutaArchivo);
        raf = new RandomAccessFile(f, "rw");
        // Si el archivo es nuevo, inicializar todos los slots como vacíos
        if (raf.length() < (long) TABLE_SIZE * TAM_REGISTRO) {
            raf.setLength((long) TABLE_SIZE * TAM_REGISTRO);
            // Escribir byte de 'ocupado=0' en cada slot
            for (int i = 0; i < TABLE_SIZE; i++) {
                long offset = (long) i * TAM_REGISTRO + TAM_LEXEMA + TAM_TIPO + TAM_LINEA + TAM_COLUMNA;
                raf.seek(offset);
                raf.writeByte(0); // ocupado = 0
                raf.writeByte(0); // colision = 0
            }
        }
    }

    /** Limpia la tabla (trunca el archivo y reinicia estructuras en memoria). */
    public void limpiar() throws IOException {
        entradas.clear();
        totalColisiones = 0;
        for (int i = 0; i < TABLE_SIZE; i++) overflow[i].clear();
        if (raf != null) {
            raf.setLength(0);
            raf.setLength((long) TABLE_SIZE * TAM_REGISTRO);
            // Re-inicializar slots vacíos
            for (int i = 0; i < TABLE_SIZE; i++) {
                long offset = (long) i * TAM_REGISTRO + TAM_LEXEMA + TAM_TIPO + TAM_LINEA + TAM_COLUMNA;
                raf.seek(offset);
                raf.writeByte(0);
                raf.writeByte(0);
            }
        }
    }

    /**
     * Calcula la posición HASH del token (ranura en la tabla).
     *
     * Polynomial Rolling Hash:
     *   hash = (Σ lexema[i] · BASE^i) mod TABLE_SIZE
     *
     * @param lexema cadena del token
     * @return índice [0, TABLE_SIZE)
     */
    public static int calcularHash(String lexema) {
        long hash = 0;
        long potencia = 1;
        for (int i = 0; i < lexema.length(); i++) {
            hash = (hash + lexema.charAt(i) * potencia) % TABLE_SIZE;
            potencia = (potencia * HASH_BASE) % TABLE_SIZE;
        }
        return (int) Math.abs(hash);
    }

    /**
     * Inserta un token en la tabla usando la función HASH.
     * Si el slot está ocupado por un lexema distinto → colisión (overflow).
     * Si ya existe el mismo lexema+tipo → no se duplica.
     *
     * @param lexema   texto del token
     * @param tipo     tipo de token
     * @param linea    línea en el fuente
     * @param columna  columna en el fuente
     * @return slot donde quedó almacenado (o -1 si fue colisión en overflow)
     */
    public int insertar(String lexema, TipoToken tipo, int linea, int columna) throws IOException {
        if (raf == null) throw new IOException("Tabla de símbolos no abierta.");

        int slot = calcularHash(lexema);

        // Verificar si ya existe (mismo lexema y tipo) en slot principal o overflow
        if (existeEntrada(lexema, tipo, slot)) return slot;

        // Leer si el slot está ocupado
        long offsetFlags = (long) slot * TAM_REGISTRO + TAM_LEXEMA + TAM_TIPO + TAM_LINEA + TAM_COLUMNA;
        raf.seek(offsetFlags);
        int ocupado = raf.readByte();

        EntradaTabla entrada = new EntradaTabla(lexema, tipo, linea, columna, slot);

        if (ocupado == 0) {
            // Slot libre → escritura directa (acceso aleatorio por HASH)
            escribirEnSlot(lexema, tipo, linea, columna, false);
            entradas.add(entrada);
            return slot;
        } else {
            // ── COLISIÓN ──────────────────────────────────────────
            // Leer el lexema que ocupa el slot
            raf.seek((long) slot * TAM_REGISTRO);
            String lexemaExistente = leerCampo(TAM_LEXEMA).trim();

            if (!lexemaExistente.equals(lexema)) {
                // Colisión real: distinto lexema, mismo slot → overflow
                totalColisiones++;
                // Marcar flag de colisión en el slot
                raf.seek(offsetFlags + 1);
                raf.writeByte(1);  // colision = 1

                overflow[slot].add(entrada);
                entradas.add(entrada);
                return -1; // indica que fue a overflow
            }
            return slot;
        }
    }

    /** Versión compatible con el código anterior (sin retornar slot). */
    public void agregarSecuencial(String lexema, TipoToken tipo, int linea, int columna) throws IOException {
        insertar(lexema, tipo, linea, columna);
    }

    /**
     * Lee el registro almacenado en el slot indicado (acceso aleatorio directo).
     */
    public EntradaTabla leerPorSlot(int slot) throws IOException {
        if (slot < 0 || slot >= TABLE_SIZE)
            throw new IOException("Slot fuera de rango: " + slot);

        raf.seek((long) slot * TAM_REGISTRO);
        String lexema  = leerCampo(TAM_LEXEMA).trim();
        String tipoStr = leerCampo(TAM_TIPO).trim();
        int linea   = raf.readInt();
        int columna = raf.readInt();
        int ocupado = raf.readByte();

        if (ocupado == 0) return null;

        TipoToken tipo;
        try { tipo = TipoToken.valueOf(tipoStr); }
        catch (Exception e) { tipo = TipoToken.ERROR; }

        return new EntradaTabla(lexema, tipo, linea, columna, slot);
    }

    /**
     * Busca un lexema en la tabla: primero en su slot HASH,
     * luego en la lista de desbordamiento si hay colisión.
     *
     * @return EntradaTabla encontrada, o null si no existe
     */
    public EntradaTabla buscar(String lexema) throws IOException {
        int slot = calcularHash(lexema);
        EntradaTabla principal = leerPorSlot(slot);

        if (principal != null && principal.getLexema().equals(lexema)) return principal;

        // Buscar en overflow del slot
        for (EntradaTabla e : overflow[slot]) {
            if (e.getLexema().equals(lexema)) return e;
        }
        return null;
    }

    // ── Getters ───────────────────────────────────────────────────

    public List<EntradaTabla> getEntradas()        { return new ArrayList<>(entradas); }
    public int getTotalColisiones()                { return totalColisiones; }
    public List<EntradaTabla> getOverflow(int slot){ return new ArrayList<>(overflow[slot]); }

    /** Devuelve todas las entradas incluyendo las de overflow (para mostrar en la tabla). */
    public List<EntradaTablaVista> getEntradasVista() {
        List<EntradaTablaVista> lista = new ArrayList<>();
        for (EntradaTabla e : entradas) {
            boolean esOverflow = (e.getSlot() == -1) ||
                    (!overflow[calcularHash(e.getLexema())].isEmpty() &&
                            overflow[calcularHash(e.getLexema())].contains(e));
            lista.add(new EntradaTablaVista(e, calcularHash(e.getLexema()), esOverflow));
        }
        return lista;
    }

    public void cerrar() {
        try { if (raf != null) raf.close(); }
        catch (IOException ignored) {}
    }

    // ══════════════════════════════════════════════════════════════
    //  Helpers privados
    // ══════════════════════════════════════════════════════════════

    private boolean existeEntrada(String lexema, TipoToken tipo, int slot) {
        for (EntradaTabla e : entradas) {
            if (e.getLexema().equals(lexema) && e.getTipo() == tipo) return true;
        }
        return false;
    }

    private void escribirEnSlot(String lexema, TipoToken tipo, int linea, int columna,
                                boolean tieneColision) throws IOException {
        int slot = calcularHash(lexema);
        raf.seek((long) slot * TAM_REGISTRO);
        escribirCampo(lexema,         TAM_LEXEMA);
        escribirCampo(tipo.name(),    TAM_TIPO);
        raf.writeInt(linea);
        raf.writeInt(columna);
        raf.writeByte(1);                          // ocupado = 1
        raf.writeByte(tieneColision ? 1 : 0);      // colision
        // Padding
        byte[] pad = new byte[TAM_PADDING];
        raf.write(pad);
    }

    private void escribirCampo(String valor, int tamano) throws IOException {
        byte[] bytes = new byte[tamano];
        byte[] src = valor.getBytes("UTF-8");
        int len = Math.min(src.length, tamano);
        System.arraycopy(src, 0, bytes, 0, len);
        for (int i = len; i < tamano; i++) bytes[i] = ' ';
        raf.write(bytes);
    }

    private String leerCampo(int tamano) throws IOException {
        byte[] bytes = new byte[tamano];
        raf.readFully(bytes);
        return new String(bytes, "UTF-8");
    }

    // ══════════════════════════════════════════════════════════════
    //  Clases internas
    // ══════════════════════════════════════════════════════════════

    public static class EntradaTabla {
        private final String   lexema;
        private final TipoToken tipo;
        private final int      linea;
        private final int      columna;
        private final int      slot;  // slot HASH donde quedó (-1 si overflow)

        public EntradaTabla(String lexema, TipoToken tipo, int linea, int columna, int slot) {
            this.lexema  = lexema;
            this.tipo    = tipo;
            this.linea   = linea;
            this.columna = columna;
            this.slot    = slot;
        }

        public String   getLexema()  { return lexema; }
        public TipoToken getTipo()   { return tipo; }
        public int      getLinea()   { return linea; }
        public int      getColumna() { return columna; }
        public int      getSlot()    { return slot; }
    }

    /** Vista enriquecida para mostrar en la TableView (incluye slot y flag de colisión). */
    public static class EntradaTablaVista {
        private final EntradaTabla entrada;
        private final int          slotHash;
        private final boolean      esColision;

        public EntradaTablaVista(EntradaTabla entrada, int slotHash, boolean esColision) {
            this.entrada    = entrada;
            this.slotHash   = slotHash;
            this.esColision = esColision;
        }

        public String  getLexema()    { return entrada.getLexema(); }
        public String  getTipo()      { return entrada.getTipo().name(); }
        public Integer getLinea()     { return entrada.getLinea(); }
        public Integer getColumna()   { return entrada.getColumna(); }
        public Integer getSlotHash()  { return slotHash; }
        public String  getColision()  { return esColision ? "⚠ COLISIÓN" : ""; }
    }
}