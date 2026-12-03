import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QaGuardTest {

    @Test
    void bloqueiaSleepNovoNumTesteDoClaude() {
        String entrada = """
                {"tool_name":"Edit","tool_input":{"file_path":"/repo/src/test/java/PedidoTest.java",
                 "old_string":"x","new_string":"    Thread.sleep(500);\n    assertThat(a).isTrue();"}}
                """;
        assertThat(QaGuard.check(entrada)).contains("T-14").contains("Thread.sleep(500)");
    }

    @Test
    void liberaQuandoOSleepSaiDoTeste() {
        String entrada = """
                {"tool_name":"Edit","tool_input":{"file_path":"/repo/src/test/java/PedidoTest.java",
                 "old_string":"Thread.sleep(500);","new_string":"await().atMost(ofSeconds(5)).until(pronto);"}}
                """;
        assertThat(QaGuard.check(entrada)).isNull();
    }

    @Test
    void liberaCodigoDeProducaoEExcecaoRegistrada() {
        String producao = """
                {"tool_input":{"file_path":"C:\\\\repo\\\\src\\\\main\\\\java\\\\Fila.java","content":"Thread.sleep(10);"}}
                """;
        String comExcecao = """
                {"tool_input":{"file_path":"C:\\\\repo\\\\src\\\\integrationTest\\\\java\\\\FilaIT.java",
                 "content":"// qa-excecao: EXC-3\nTimeUnit.SECONDS.sleep(1);"}}
                """;
        assertThat(QaGuard.check(producao)).isNull();
        assertThat(QaGuard.check(comExcecao)).isNull();
    }

    @Test
    void caminhoDoWindowsEPatchDoCodexTambemSaoVerificados() {
        String windows = """
                {"tool_input":{"file_path":"C:\\\\repo\\\\src\\\\functionalTest\\\\java\\\\ApiFT.java","content":"MILLISECONDS.sleep(200);"}}
                """;
        String patch = """
                {"tool_name":"apply_patch","tool_input":{"command":"*** Begin Patch\n*** Update File: src/test/java/PedidoTest.java\n@@\n-    pronto();\n+    Thread.sleep(100);\n*** End Patch"}}
                """;
        assertThat(QaGuard.check(windows)).contains("T-14");
        assertThat(QaGuard.check(patch)).contains("T-14");
    }
}
