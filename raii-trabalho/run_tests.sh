#!/usr/bin/env bash
# Compila as duas implementacoes e executa os casos T1-T7 em ambas.
# Para cada caso verifica: (a) stdout igual ao esperado, (b) codigo de saida,
# (c) numero de arquivos fechados (--trace) igual ao numero de arquivos abertos.
set -u
cd "$(dirname "$0")"
D=tests/dados
BUILD=build
mkdir -p "$BUILD"

g++ -std=c++17 -Wall -Wextra -O2 -o "$BUILD/wc_report" cpp/wc_report.cpp || exit 1
javac -d "$BUILD" java/WcReport.java 2>&1 | grep -v '^Picked up' ; [ -f "$BUILD/WcReport.class" ] || exit 1

falhas=0
# caso  exit  fechamentos_esperados  arquivos...
casos=(
  "T1 0 1 $D/valido1.txt"
  "T2 0 2 $D/valido1.txt $D/valido2.txt"
  "T3 1 0 $D/nao_existe.txt"
  "T4 1 1 $D/com_erro.txt"
  "T5 1 4 $D/valido1.txt $D/nao_existe.txt $D/com_erro.txt $D/valido2.txt $D/vazio.txt"
  "T6 0 1 $D/vazio.txt"
  "T7 1 0 $D/pasta"
)

for linha in "${casos[@]}"; do
  read -r nome exit_esp fech_esp args <<<"$linha"
  for impl in cpp java; do
    if [ "$impl" = cpp ]; then cmd=("$BUILD/wc_report" --trace)
    else cmd=(java -cp "$BUILD" WcReport --trace); fi
    # shellcheck disable=SC2086
    "${cmd[@]}" $args >"$BUILD/$nome.$impl.out" 2>"$BUILD/$nome.$impl.err.raw"
    code=$?
    grep -v '^Picked up' "$BUILD/$nome.$impl.err.raw" >"$BUILD/$nome.$impl.err"
    fech=$(grep -c 'arquivo fechado' "$BUILD/$nome.$impl.err")
    ok=1
    diff -q "$BUILD/$nome.$impl.out" "tests/esperado/$nome.out" >/dev/null || ok=0
    [ "$code" -eq "$exit_esp" ] || ok=0
    [ "$fech" -eq "$fech_esp" ] || ok=0
    if [ $ok -eq 1 ]; then
      printf 'PASS %s [%s] saida=%s fechamentos=%s\n' "$nome" "$impl" "$code" "$fech"
    else
      printf 'FAIL %s [%s] saida=%s (esp. %s) fechamentos=%s (esp. %s)\n' "$nome" "$impl" "$code" "$exit_esp" "$fech" "$fech_esp"
      diff "$BUILD/$nome.$impl.out" "tests/esperado/$nome.out" | head -n 10
      falhas=$((falhas+1))
    fi
  done
done

echo
[ $falhas -eq 0 ] && echo "Todos os testes passaram." || echo "$falhas falha(s)."
exit $falhas
