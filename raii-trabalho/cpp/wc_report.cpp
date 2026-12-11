// wc_report.cpp -- Relatorio de linhas/palavras/caracteres usando RAII (C++17).
//
// Criterios de contagem (identicos aos da versao Java):
//   * Linha ......: sequencia de bytes terminada por '\n'. A ultima linha, se nao
//                   terminar em '\n', tambem conta, desde que nao seja vazia.
//   * Palavra ....: sequencia maxima de bytes que nao sao espacos em branco.
//                   Espacos em branco: ' ', '\t', '\n', '\r', '\v', '\f'.
//   * Caracteres .: numero de bytes lidos, incluindo os '\n' (equivale a `wc -c`).
//
// Uso: wc_report [--trace] arquivo1 [arquivo2 ...]
//   --trace  imprime em stderr uma mensagem cada vez que um arquivo e fechado.
//
// Codigo de saida: 0 = tudo certo; 1 = houve ao menos um erro; 2 = uso incorreto.

#include <cstddef>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <stdexcept>
#include <string>
#include <vector>

namespace fs = std::filesystem;

// ---------------------------------------------------------------------------
// Erros recuperaveis relativos a um arquivo (excecoes).
// ---------------------------------------------------------------------------
struct ErroArquivo : std::runtime_error {
    using std::runtime_error::runtime_error;
};
struct ErroAbertura : ErroArquivo {
    explicit ErroAbertura(const std::string& caminho)
        : ErroArquivo("ERRO [abertura]: nao foi possivel abrir '" + caminho + "'") {}
};
struct ErroLeitura : ErroArquivo {
    explicit ErroLeitura(const std::string& caminho)
        : ErroArquivo("ERRO [leitura]: falha ao ler '" + caminho + "'") {}
};

// ---------------------------------------------------------------------------
// ArquivoTexto: classe RAII.
//   * Aquisicao = construtor (abre o arquivo; se falhar, lanca excecao e o
//     objeto nunca chega a existir).
//   * Liberacao = destrutor (o std::ifstream membro e destruido e fecha o
//     arquivo automaticamente ao fim do tempo de vida do objeto).
// Nao e copiavel: o recurso tem um unico dono.
// ---------------------------------------------------------------------------
class ArquivoTexto {
public:
    ArquivoTexto(const std::string& caminho, bool trace)
        : caminho_(caminho), trace_(false) {
        std::error_code ec;
        if (fs::is_directory(caminho, ec)) throw ErroAbertura(caminho);
        in_.open(caminho, std::ios::in | std::ios::binary);
        if (!in_.is_open()) throw ErroAbertura(caminho);
        trace_ = trace;  // so ha o que "fechar" depois que a abertura teve sucesso
    }

    ~ArquivoTexto() {
        // O corpo do destrutor roda imediatamente antes da destruicao dos
        // membros; logo, in_ ainda e fechado por seu proprio destrutor logo apos.
        if (trace_) std::cerr << "[trace] arquivo fechado: " << caminho_ << '\n';
    }

    ArquivoTexto(const ArquivoTexto&) = delete;
    ArquivoTexto& operator=(const ArquivoTexto&) = delete;

    // Le uma linha (sem o '\n'). Retorna false no fim do arquivo.
    // `terminada` indica se a linha terminava em '\n'.
    bool lerLinha(std::string& linha, bool& terminada) {
        if (!std::getline(in_, linha)) {
            if (in_.bad()) throw ErroLeitura(caminho_);
            return false;  // fim normal do arquivo
        }
        terminada = !in_.eof();
        return true;
    }

private:
    std::string caminho_;
    bool trace_;
    std::ifstream in_;
};

// ---------------------------------------------------------------------------
struct Contagem {
    std::size_t linhas = 0, palavras = 0, caracteres = 0;
};

enum class Status { Ok, MarcadorErro };

struct Resultado {
    Status status = Status::Ok;
    Contagem contagem;
    std::size_t linhaDoMarcador = 0;
};

static bool ehEspaco(unsigned char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\v' || c == '\f';
}

static std::size_t contarPalavras(const std::string& linha) {
    std::size_t n = 0;
    bool dentro = false;
    for (unsigned char c : linha) {
        if (ehEspaco(c)) {
            dentro = false;
        } else if (!dentro) {
            dentro = true;
            ++n;
        }
    }
    return n;
}

// Processa um arquivo. Ha tres formas de sair da funcao e, em todas, o
// destrutor de `arq` fecha o arquivo:
//   1. fim normal do laco (return no final);
//   2. retorno antecipado ao achar #ERRO#;
//   3. excecao (ErroLeitura vinda de lerLinha; ErroAbertura vinda do construtor).
static Resultado processarArquivo(const std::string& caminho, bool trace) {
    ArquivoTexto arq(caminho, trace);  // aquisicao = inicializacao

    Resultado r;
    std::string linha;
    bool terminada = false;
    std::size_t numLinha = 0;

    while (arq.lerLinha(linha, terminada)) {
        ++numLinha;
        if (linha.find("#ERRO#") != std::string::npos) {
            r.status = Status::MarcadorErro;  // retorno antecipado
            r.linhaDoMarcador = numLinha;
            return r;
        }
        r.contagem.linhas += 1;
        r.contagem.palavras += contarPalavras(linha);
        r.contagem.caracteres += linha.size() + (terminada ? 1 : 0);
    }
    return r;
}

int main(int argc, char* argv[]) {
    bool trace = false;
    std::vector<std::string> arquivos;
    for (int i = 1; i < argc; ++i) {
        std::string a = argv[i];
        if (a == "--trace") trace = true;
        else arquivos.push_back(a);
    }
    if (arquivos.empty()) {
        std::cerr << "Uso: wc_report [--trace] arquivo1 [arquivo2 ...]\n";
        return 2;
    }

    Contagem total;
    std::size_t sucessos = 0, erros = 0;

    for (const std::string& caminho : arquivos) {
        try {
            Resultado r = processarArquivo(caminho, trace);
            if (r.status == Status::MarcadorErro) {
                std::cout << "ERRO [marcador]: sequencia #ERRO# na linha " << r.linhaDoMarcador
                          << " de '" << caminho << "'; processamento interrompido\n";
                ++erros;
            } else {
                std::cout << "Arquivo: " << caminho << " | linhas: " << r.contagem.linhas
                          << " | palavras: " << r.contagem.palavras
                          << " | caracteres: " << r.contagem.caracteres << '\n';
                total.linhas += r.contagem.linhas;
                total.palavras += r.contagem.palavras;
                total.caracteres += r.contagem.caracteres;
                ++sucessos;
            }
        } catch (const ErroArquivo& e) {
            std::cout << e.what() << '\n';
            ++erros;
        }
    }

    std::cout << "Totais (" << sucessos << " arquivo(s) processado(s) com sucesso): linhas="
              << total.linhas << " palavras=" << total.palavras
              << " caracteres=" << total.caracteres << '\n';
    return erros == 0 ? 0 : 1;
}
