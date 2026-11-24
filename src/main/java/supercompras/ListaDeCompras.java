package supercompras;

import java.util.Collections;
import java.util.Map;

/**
 * Lista de compras de um comprador (RN-02), imutavel e ja validada: so existe
 * se nasceu da fabrica {@link #de(Map)} (parse, don't validate). Quem recebe uma
 * ListaDeCompras nao precisa validar de novo.
 */
final class ListaDeCompras {

    private final Map<String, Integer> itens;

    private ListaDeCompras(Map<String, Integer> copiaValidada) {
        this.itens = Collections.unmodifiableMap(copiaValidada);
    }

    /**
     * Copia o mapa nao confiavel (snapshot unico) e valida a copia.
     *
     * @throws EntradaInvalidaException se o mapa viola a RN-02 ou quebra ao ser lido
     */
    static ListaDeCompras de(Map<String, Integer> bruta) {
        Map<String, Integer> copia = ValidadorEntrada.copiar(bruta);
        ValidadorEntrada.validarLista(copia);
        return new ListaDeCompras(copia);
    }

    /** SKU para quantidade, sem possibilidade de alteracao (UnsupportedOperationException). */
    Map<String, Integer> itens() {
        return itens;
    }
}
