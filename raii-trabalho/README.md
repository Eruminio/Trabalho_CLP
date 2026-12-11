## Estrutura

```
cpp/wc_report.cpp          implementação C++17 (RAII: construtor/destrutor)
java/WcReport.java         implementação Java 17+ (AutoCloseable + try-with-resources)
tests/dados/               arquivos de entrada dos testes
tests/esperado/            saídas esperadas (T1..T7)
run_tests.sh               compila as duas versões e roda todos os testes
relatorio/                 relatório em PDF (a ser adicionado pelo grupo)
```

## Requisitos

- `g++` com suporte a C++17 (testado com g++ 13)
- JDK 17 ou superior (testado com javac 21)
- `bash` (para `run_tests.sh`)

## Compilação e execução

```bash
# C++
g++ -std=c++17 -Wall -Wextra -O2 -o wc_report cpp/wc_report.cpp
./wc_report [--trace] arquivo1 [arquivo2 ...]

# Java
javac -d build java/WcReport.java
java -cp build WcReport [--trace] arquivo1 [arquivo2 ...]
```

- `--trace` imprime em **stderr** uma linha `[trace] arquivo fechado: <nome>`
  no momento em que cada arquivo é fechado (destrutor em C++, `close()` em
  Java). A saída do relatório vai para **stdout**.
- Código de saída: `0` sem erros; `1` se algum arquivo falhou; `2` uso incorreto.

## Executar todos os testes

```bash
./run_tests.sh
```

Para cada caso e cada linguagem, o script verifica: (a) stdout idêntico ao
esperado em `tests/esperado/`; (b) código de saída; (c) que o número de
mensagens `arquivo fechado` é igual ao número de arquivos abertos com sucesso.

| Teste | Situação | Entrada | Esperado |
|-------|----------|---------|----------|
| T1 | Um arquivo válido | `valido1.txt` | 3 linhas, 8 palavras, 62 caracteres |
| T2 | Múltiplos arquivos válidos | `valido1.txt valido2.txt` | individuais + totais (7 / 18 / 128) |
| T3 | Arquivo inexistente | `nao_existe.txt` | erro de abertura informado |
| T4 | Arquivo com `#ERRO#` | `com_erro.txt` | processamento interrompido na linha 3 |
| T5 | Erro em arquivo intermediário | `valido1 nao_existe com_erro valido2 vazio` | demais arquivos processados; totais só dos bem-sucedidos |
| T6 | Arquivo vazio | `vazio.txt` | 0 / 0 / 0 |
| T7 (extra) | Diretório no lugar de arquivo | `pasta` | erro de abertura informado |

## Critérios de contagem (iguais nas duas linguagens)

- **Linha:** sequência de bytes terminada por `\n`. A última linha, se não
  terminar em `\n`, também conta, desde que não seja vazia. Linhas em branco
  contam. `\r` não é separador (em arquivos CRLF ele fica no fim da linha).
- **Palavra:** sequência máxima de bytes que não são espaço em branco
  (`' '`, `\t`, `\n`, `\r`, `\v`, `\f`). Ex.: `try-with-resources` é uma palavra.
- **Caracteres:** número de **bytes** lidos, incluindo os `\n`
  (equivale a `wc -c`). Em Java o arquivo é decodificado em ISO-8859-1
  (1 byte → 1 `char`) para que acentos em UTF-8 sejam contados do mesmo modo
  que em C++. Isso é uma escolha documentada, não contagem de pontos de código Unicode.
- **`#ERRO#`:** se qualquer linha contiver essa sequência, o processamento
  *daquele* arquivo é interrompido, o erro é informado e o arquivo **não**
  entra nos totais. Os arquivos seguintes continuam a ser processados.
- **Totais:** somam apenas os arquivos processados com sucesso.

## Como cada versão garante a liberação do arquivo

**C++ (`ArquivoTexto`)** — a classe abre o arquivo no construtor e o
`std::ifstream` membro é fechado pelo seu destrutor quando o objeto sai de
escopo. `processarArquivo` declara o objeto como variável local; fim normal do
laço, `return` antecipado ao achar `#ERRO#` e exceção (`ErroLeitura`)
terminam o escopo e, portanto, o tempo de vida do objeto. Nenhuma chamada
a `close()` aparece no código.

**Java (`ArquivoTexto`)** — a classe implementa `AutoCloseable` e é
declarada no cabeçalho do `try (...)`. O compilador gera o `finally` que
chama `close()` no fim normal, no `return` antecipado e em exceções.
Nenhuma chamada explícita a `close()` aparece nos caminhos de execução.
