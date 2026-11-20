package supercompras;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Validação da entrada do sistema (RN-01 e RN-02). Fica na fronteira
 * (barricada): quem chama depois de {@code validar...} pode confiar no dado.
 */
final class ValidadorEntrada {

    static final String MSG_COMPRADOR_INVALIDO = "identificador de comprador inválido";

    /** RN-01: 3 a 30 caracteres, começando por [a-z0-9]. Compilado uma vez. */
    private static final int TAMANHO_MINIMO_COMPRADOR = 3;
    private static final int TAMANHO_MAXIMO_COMPRADOR = 30;
    private static final Pattern COMPRADOR = Pattern.compile(
            "[a-z0-9][a-z0-9_.-]{" + (TAMANHO_MINIMO_COMPRADOR - 1) + ","
                    + (TAMANHO_MAXIMO_COMPRADOR - 1) + "}");

    static final String MSG_LISTA_INVALIDA = "lista de compras inválida";
    private static final int MINIMO_ITENS = 1;
    private static final int MAXIMO_ITENS = 20;

    /** RN-02: três letras maiúsculas ASCII, hífen, quatro dígitos ASCII ([0-9], não \\d). */
    private static final Pattern SKU = Pattern.compile("[A-Z]{3}-[0-9]{4}");

    private static final int QUANTIDADE_MINIMA = 1;
    private static final int QUANTIDADE_MAXIMA = 999;

    private ValidadorEntrada() {
    }

    /** @throws EntradaInvalidaException se o identificador viola a RN-01 */
    static void validarComprador(String compradorId) {
        if (compradorId == null || !COMPRADOR.matcher(compradorId).matches()) {
            throw new EntradaInvalidaException(MSG_COMPRADOR_INVALIDO);
        }
    }

    /** @throws EntradaInvalidaException se a lista viola a RN-02 */
    static void validarLista(Map<String, Integer> itens) {
        if (itens == null || itens.size() < MINIMO_ITENS || itens.size() > MAXIMO_ITENS) {
            throw new EntradaInvalidaException(MSG_LISTA_INVALIDA);
        }
        for (Map.Entry<String, Integer> item : itens.entrySet()) {
            if (!skuValido(item.getKey()) || !quantidadeValida(item.getValue())) {
                throw new EntradaInvalidaException(MSG_LISTA_INVALIDA);
            }
        }
    }

    private static boolean skuValido(String sku) {
        return sku != null && SKU.matcher(sku).matches();
    }

    private static boolean quantidadeValida(Integer quantidade) {
        return quantidade != null && quantidade >= QUANTIDADE_MINIMA && quantidade <= QUANTIDADE_MAXIMA;
    }
}
