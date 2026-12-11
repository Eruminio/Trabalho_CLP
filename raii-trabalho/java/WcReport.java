// WcReport.java -- Relatorio de linhas/palavras/caracteres usando
// AutoCloseable + try-with-resources (Java 17+).
//
// Criterios de contagem (identicos aos da versao C++):
//   * Linha ......: sequencia de bytes terminada por '\n'. A ultima linha, se nao
//                   terminar em '\n', tambem conta, desde que nao seja vazia.
//   * Palavra ....: sequencia maxima de bytes que nao sao espacos em branco.
//                   Espacos em branco: ' ', '\t', '\n', '\r', '\u000B', '\f'.
//   * Caracteres .: numero de bytes lidos, incluindo os '\n' (equivale a `wc -c`).
//                   Para isso o arquivo e decodificado em ISO-8859-1, que mapeia
//                   1 byte -> 1 char, e as linhas sao separadas apenas por '\n'
//                   (readLine() de BufferedReader tambem separaria em '\r', por
//                   isso nao e usado).
//
// Uso: java WcReport [--trace] arquivo1 [arquivo2 ...]
//   --trace  imprime em stderr uma mensagem cada vez que um arquivo e fechado.
//
// Codigo de saida: 0 = tudo certo; 1 = houve ao menos um erro; 2 = uso incorreto.

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class WcReport {

    // -----------------------------------------------------------------------
    // Erros recuperaveis relativos a um arquivo (excecoes verificadas).
    // -----------------------------------------------------------------------
    static class ErroArquivo extends Exception {
        ErroArquivo(String msg) { super(msg); }
    }
    static class ErroAbertura extends ErroArquivo {
        ErroAbertura(String caminho) {
            super("ERRO [abertura]: nao foi possivel abrir '" + caminho + "'");
        }
    }
    static class ErroLeitura extends ErroArquivo {
        ErroLeitura(String caminho) {
            super("ERRO [leitura]: falha ao ler '" + caminho + "'");
        }
    }

    // -----------------------------------------------------------------------
    // ArquivoTexto: recurso AutoCloseable.
    //   * Aquisicao = construtor (abre o arquivo).
    //   * Liberacao = close(), chamado AUTOMATICAMENTE pelo try-with-resources
    //     (o compilador gera o bloco finally correspondente).
    // Diferente de C++, nada impede o programador de escrever
    // `new ArquivoTexto(...)` fora de um try-with-resources e esquecer o close().
    // -----------------------------------------------------------------------
    static class ArquivoTexto implements AutoCloseable {
        private final String caminho;
        private final boolean trace;
        private final BufferedReader leitor;
        boolean terminada;  // a ultima linha lida terminava em '\n'?

        ArquivoTexto(String caminho, boolean trace) throws ErroAbertura {
            this.caminho = caminho;
            this.trace = trace;
            File f = new File(caminho);
            if (f.isDirectory()) throw new ErroAbertura(caminho);
            try {
                this.leitor = new BufferedReader(new InputStreamReader(
                        new FileInputStream(f), StandardCharsets.ISO_8859_1));
            } catch (IOException e) {  // FileNotFoundException, sem permissao etc.
                throw new ErroAbertura(caminho);
            }
        }

        // Le uma linha (sem o '\n'). Retorna null no fim do arquivo.
        String lerLinha() throws ErroLeitura {
            try {
                StringBuilder sb = new StringBuilder();
                int c;
                while ((c = leitor.read()) != -1) {
                    if (c == '\n') {
                        terminada = true;
                        return sb.toString();
                    }
                    sb.append((char) c);
                }
                if (sb.length() == 0) return null;  // fim normal do arquivo
                terminada = false;
                return sb.toString();
            } catch (IOException e) {
                throw new ErroLeitura(caminho);
            }
        }

        @Override
        public void close() throws IOException {
            try {
                leitor.close();
            } finally {
                if (trace) System.err.print("[trace] arquivo fechado: " + caminho + "\n");
            }
        }
    }

    // -----------------------------------------------------------------------
    static class Contagem {
        long linhas, palavras, caracteres;
    }

    enum Status { OK, MARCADOR_ERRO }

    record Resultado(Status status, Contagem contagem, long linhaDoMarcador) {}

    static boolean ehEspaco(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == 0x0B || c == '\f';
    }

    static long contarPalavras(String linha) {
        long n = 0;
        boolean dentro = false;
        for (int i = 0; i < linha.length(); i++) {
            if (ehEspaco(linha.charAt(i))) {
                dentro = false;
            } else if (!dentro) {
                dentro = true;
                n++;
            }
        }
        return n;
    }

    // Processa um arquivo. Em todas as saidas do bloco try (fim normal, retorno
    // antecipado ao achar #ERRO#, ou excecao) o try-with-resources chama close().
    static Resultado processarArquivo(String caminho, boolean trace)
            throws ErroArquivo, IOException {
        Contagem c = new Contagem();
        long numLinha = 0;

        try (ArquivoTexto arq = new ArquivoTexto(caminho, trace)) {  // aquisicao
            String linha;
            while ((linha = arq.lerLinha()) != null) {
                numLinha++;
                if (linha.contains("#ERRO#")) {
                    return new Resultado(Status.MARCADOR_ERRO, c, numLinha);  // retorno antecipado
                }
                c.linhas += 1;
                c.palavras += contarPalavras(linha);
                c.caracteres += linha.length() + (arq.terminada ? 1 : 0);
            }
        }  // <- close() e chamado aqui, automaticamente
        return new Resultado(Status.OK, c, 0);
    }

    public static void main(String[] args) {
        boolean trace = false;
        List<String> arquivos = new ArrayList<>();
        for (String a : args) {
            if (a.equals("--trace")) trace = true;
            else arquivos.add(a);
        }
        if (arquivos.isEmpty()) {
            System.err.println("Uso: java WcReport [--trace] arquivo1 [arquivo2 ...]");
            System.exit(2);
        }

        Contagem total = new Contagem();
        long sucessos = 0, erros = 0;

        for (String caminho : arquivos) {
            try {
                Resultado r = processarArquivo(caminho, trace);
                if (r.status() == Status.MARCADOR_ERRO) {
                    System.out.print("ERRO [marcador]: sequencia #ERRO# na linha "
                            + r.linhaDoMarcador() + " de '" + caminho
                            + "'; processamento interrompido\n");
                    erros++;
                } else {
                    Contagem c = r.contagem();
                    System.out.print("Arquivo: " + caminho + " | linhas: " + c.linhas
                            + " | palavras: " + c.palavras
                            + " | caracteres: " + c.caracteres + "\n");
                    total.linhas += c.linhas;
                    total.palavras += c.palavras;
                    total.caracteres += c.caracteres;
                    sucessos++;
                }
            } catch (ErroArquivo e) {
                System.out.print(e.getMessage() + "\n");
                erros++;
            } catch (IOException e) {  // falha ao FECHAR o arquivo
                System.out.print("ERRO [leitura]: falha ao fechar '" + caminho + "'\n");
                erros++;
            }
        }

        System.out.print("Totais (" + sucessos + " arquivo(s) processado(s) com sucesso): linhas="
                + total.linhas + " palavras=" + total.palavras
                + " caracteres=" + total.caracteres + "\n");
        System.out.flush();
        System.exit(erros == 0 ? 0 : 1);
    }
}
