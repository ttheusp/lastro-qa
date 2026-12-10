import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Projetos mínimos de outro domínio: componente Gradle + JUnit 5 e projeto de uat Maven + TestNG. */
class QaInventarioTest {

    static final LocalDate DATA = LocalDate.of(2026, 12, 10);

    @TempDir
    Path raiz;

    Path componente;
    Path uat;

    @BeforeEach
    void projetos() throws IOException {
        componente = raiz.resolve("pedidos");
        uat = raiz.resolve("pedidos-api-test");
        write(componente, "build.gradle.kts", "plugins { java }\n");
        write(componente, "src/main/java/loja/PedidoController.java", """
                package loja;
                @RestController
                @RequestMapping("/pedidos")
                class PedidoController {
                    @PostMapping
                    Pedido criar(@RequestBody NovoPedido p) { return null; }
                    @GetMapping("/{id}")
                    Pedido buscar(@PathVariable String id) { return null; }
                    @PostMapping(path = "/{id}/cancelamento")
                    void cancelar(@PathVariable String id) { }
                    @RequestMapping(value = "/relatorio", method = RequestMethod.GET)
                    String relatorio() { return ""; }
                }
                """);
        write(componente, "src/main/java/loja/FaturamentoListener.java", """
                package loja;
                class FaturamentoListener {
                    @KafkaListener(topics = "faturamento.resultado.v1", groupId = "pedidos")
                    void ouvir(String evento) { }
                    // @KafkaListener(topics = "comentado.v1")
                }
                """);
        write(componente, "src/test/java/loja/PoliticaDeFreteTest.java", """
                package loja;
                import org.junit.jupiter.api.Test;
                import org.junit.jupiter.params.ParameterizedTest;
                class PoliticaDeFreteTest {
                    @ParameterizedTest(name = "{0}")
                    @ValueSource(strings = {"199.89", "199.90"})
                    void deveCalcularFrete(String valor) { assertThat(valor).isNotNull(); }
                    @Test void deveIsentarAcimaDoMinimo() { assertThat(1).isEqualTo(1); }
                }
                """);
        write(componente, "src/test/java/loja/PedidoRepositoryTest.java", """
                package loja;
                import org.junit.jupiter.api.Test;
                @DataJpaTest
                class PedidoRepositoryTest {
                    @Test void deveGravarPedido() { assertThat(repo.count()).isEqualTo(1); }
                }
                """);
        write(componente, "src/functionalTest/java/loja/PedidoFunctionalTest.java", """
                package loja;
                import org.junit.jupiter.api.*;
                @Tag("LOJ-20")
                class PedidoFunctionalTest {
                    @Test
                    @DisplayName("CA-1: cria o pedido")
                    void deveCriarPedido() {
                        given().body(pedido).when().post("/pedidos").then().statusCode(201).body("status", equalTo("ABERTO"));
                    }
                    @Test
                    @Disabled("instável, LOJ-99")
                    void deveBuscarPedido() {
                        given().when().get("/pedidos/{id}", id).then().statusCode(200);
                    }
                }
                """);
        write(uat, "pom.xml", "<project><dependencies><dependency><artifactId>testng</artifactId></dependency></dependencies></project>\n");
        write(uat, "src/test/java/loja/uat/CancelamentoTest.java", """
                package loja.uat;
                import org.testng.annotations.Test;
                public class CancelamentoTest {
                    @Test(groups = {"LOJ-T41", "regressivo"}, description = "Cancela pedido aberto")
                    public void cancelaPedido() throws Exception {
                        String id = "123456";
                        given().when().post("/pedidos/" + id + "/cancelamento").then().statusCode(200);
                        Thread.sleep(5000);
                    }
                    @Test(dependsOnMethods = "cancelaPedido", priority = 2)
                    public void consultaCancelado() {
                        Response r = given().get("/pedidos/123456");
                        Assert.assertEquals(r.statusCode(), 200);
                        Assert.assertEquals(r.path("status"), "CANCELADO");
                    }
                    @Test(enabled = false)
                    public void cancelaFaturado() { }
                    @Test(dataProvider = "valores")
                    public void publicaEvento(String valor) {
                        kafka.send("pedidos.cancelados.v1", valor);
                        await().untilAsserted(() -> assertTrue(true));
                    }
                }
                """);
    }

    @Test
    void deveInventariarComponenteEUatComCamadasSinaisEPontosSemTeste() {
        String md = QaInventario.inventory(componente, QaInventario.findUatProject(componente), DATA);

        assertThat(md).contains("| componente | `pedidos` | Gradle | JUnit 5 |", "| uat | `pedidos-api-test` | Maven | TestNG |");
        assertThat(md).contains(
                "| componente | unitário | 1 | 2 | 0 |",
                "| componente | integrado? | 1 | 1 | 0 |",
                "| componente | funcional | 1 | 2 | 1 |",
                "| uat | uat | 1 | 4 | 1 |");
        assertThat(md).contains(
                "| `CancelamentoTest#cancelaPedido` | POST /pedidos/… | LOJ-T41, regressivo | não | 1 | espera fixa, ID literal?, só status? | Cancela pedido aberto |",
                "| `CancelamentoTest#consultaCancelado` | GET /pedidos/123456 |  | não | 2 | depende de outro teste, ordem, ID literal? |  |",
                "| `CancelamentoTest#cancelaFaturado` |  |  | sim, sem motivo | 0 | sem asserção no método? |  |");
        assertThat(md).contains("| `CancelamentoTest#publicaEvento` | pedidos.cancelados.v1 |", "asserção que sempre passa", "parametrizado");
        assertThat(md).contains("| `PedidoFunctionalTest` | funcional | 2 | POST /pedidos, GET /pedidos/{id} | 1 |");
        assertThat(md).contains(
                "| HTTP | `POST /pedidos` | src/main/java/loja/PedidoController.java:5 | PedidoFunctionalTest#deveCriarPedido |",
                "| HTTP | `GET /pedidos/{id}` | src/main/java/loja/PedidoController.java:7 | PedidoFunctionalTest#deveBuscarPedido, CancelamentoTest#consultaCancelado |",
                "| HTTP | `POST /pedidos/{id}/cancelamento` | src/main/java/loja/PedidoController.java:9 | CancelamentoTest#cancelaPedido |",
                "| HTTP | `GET /pedidos/relatorio` | src/main/java/loja/PedidoController.java:11 | **nenhum** |",
                "| consumidor | `faturamento.resultado.v1` | src/main/java/loja/FaturamentoListener.java:3 | **nenhum** |",
                "2 ponto(s) de entrada sem teste");
        assertThat(md).doesNotContain("comentado.v1");
    }

    @Test
    void deveDetectarDisabledComMotivoEDescricaoDoJunit() {
        String md = QaInventario.inventory(componente, null, DATA);

        assertThat(md).contains("| uat | não encontrado | — | — |").doesNotContain("## Testes de uat");
        QaInventario.Project p = QaInventario.scan(componente, false);
        var buscar = p.classes().stream().flatMap(c -> c.methods().stream())
                .filter(m -> m.name().equals("deveBuscarPedido")).findFirst().orElseThrow();
        assertThat(buscar.disabled()).isEqualTo("sim: instável, LOJ-99");
        assertThat(buscar.tags()).containsExactly("LOJ-20");
        var criar = p.classes().stream().flatMap(c -> c.methods().stream())
                .filter(m -> m.name().equals("deveCriarPedido")).findFirst().orElseThrow();
        assertThat(criar.description()).isEqualTo("CA-1: cria o pedido");
        assertThat(criar.assertions()).isEqualTo(2);
        assertThat(criar.signals()).doesNotContain("só status?");
    }

    @Test
    void deveFazerATriagemDeVariosComponentes() throws IOException {
        write(raiz.resolve("estoque"), "build.gradle", "");
        write(raiz.resolve("estoque"), "src/test/java/EstoqueTest.java", "import org.junit.jupiter.api.Test;\nclass EstoqueTest { @Test void a() { assertThat(1).isOne(); } }\n");
        write(raiz.resolve("frete-api-test"), "pom.xml", "<project/>");
        write(raiz.resolve("frete-api-test"), "src/test/java/FreteTest.java", "import org.testng.annotations.Test;\npublic class FreteTest { @Test public void a() { Thread.sleep(1); } }\n");

        String md = QaInventario.triage(java.util.List.of(raiz), DATA);

        assertThat(md).contains(
                "| estoque (sem uat) | 1 | 0 | 0 | 0 | 0 | 0% | 0 | 0 |",
                "| frete (só uat) | 0 | 0 | 0 | 0 | 1 | 100% | 0 | 1 |",
                "| pedidos | 2 | 1 | 2 | 0 | 4 | 44% | 1 | 1 |");
    }

    @Test
    void deveIgnorarComentariosEStringsAoCasarChaves() {
        String code = QaInventario.stripComments("""
                class A { // }
                  /* { */ String s = "}"; String t = \"\"\"
                  {
                  \"\"\";
                }
                """);
        int open = code.indexOf('{');
        assertThat(QaInventario.matching(code, open, '{', '}')).isEqualTo(code.lastIndexOf('}'));
    }

    private static void write(Path base, String name, String content) throws IOException {
        Path file = base.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
