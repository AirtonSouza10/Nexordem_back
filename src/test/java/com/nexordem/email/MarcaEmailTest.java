package com.nexordem.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.nexordem.dto.LogotipoEfetivoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.enumerator.OrigemLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.LogotipoService;

class MarcaEmailTest {

    private final LogotipoService logotipos = mock(LogotipoService.class);
    private final LogotiposImpressao impressao = mock(LogotiposImpressao.class);
    private final ArquivoService arquivos = mock(ArquivoService.class);
    private final MarcaEmail marca = new MarcaEmail(logotipos, impressao, arquivos);

    MarcaEmailTest() {
        ReflectionTestUtils.setField(marca, "apiUrl", "https://api.exemplo/");
    }

    @Test
    void logoDoClienteComProporcaoESemEleONexordem() {
        UUID png = UUID.randomUUID();
        when(logotipos.efetivo(2L, VarianteLogotipo.PRINCIPAL)).thenReturn(new LogotipoEfetivoDTO(
                VarianteLogotipo.PRINCIPAL, OrigemLogotipo.CLIENTE, 5L, null, "Ágora", "/api/v1/publico/arquivos/x",
                "/api/v1/publico/arquivos/" + png, 1000, 250));
        MarcaEmail.Marca m = marca.daUnidade(2L, "Ceilândia");
        assertThat(m.logoUrl()).isEqualTo("https://api.exemplo/api/v1/publico/arquivos/" + png);
        assertThat(m.altura()).isEqualTo(48);
        assertThat(m.largura()).isEqualTo(192);
        assertThat(m.alt()).isEqualTo("Logotipo da Ceilândia");

        // logo muito largo: limita a largura e reduz a altura
        when(logotipos.efetivo(3L, VarianteLogotipo.PRINCIPAL)).thenReturn(new LogotipoEfetivoDTO(
                VarianteLogotipo.PRINCIPAL, OrigemLogotipo.UNIDADE, 6L, 3L, "Faixa", null,
                "/api/v1/publico/arquivos/" + png, 2000, 100));
        MarcaEmail.Marca larga = marca.daUnidade(3L, "Outra");
        assertThat(larga.largura()).isEqualTo(MarcaEmail.LARGURA_MAXIMA);
        assertThat(larga.altura()).isEqualTo(16);

        when(logotipos.efetivo(null, VarianteLogotipo.PRINCIPAL))
                .thenReturn(LogotipoEfetivoDTO.nexordem(VarianteLogotipo.PRINCIPAL));
        MarcaEmail.Marca nx = marca.daUnidade(null, null);
        assertThat(nx.logoUrl()).isEqualTo("https://api.exemplo" + MarcaEmail.CAMINHO_NEXORDEM);
        assertThat(nx.alt()).isEqualTo("Nexordem");
    }

    @Test
    void anexoInlineSoQuandoConfiguradoETrocaAUrlPeloCid() {
        UUID id = UUID.randomUUID();
        String url = "https://api.exemplo/api/v1/publico/arquivos/" + id;
        String corpo = new MarcaEmail.Marca("U", url, 100, 48, "U").img() + "<p>oi</p>";
        assertThat(marca.paraAnexo(corpo)).isEmpty();

        ReflectionTestUtils.setField(marca, "logoInline", true);
        Arquivo a = new Arquivo();
        when(arquivos.buscar(id)).thenReturn(a);
        when(arquivos.conteudo(any(Arquivo.class))).thenReturn(new byte[] { 1, 2, 3 });
        var anexo = marca.paraAnexo(corpo).orElseThrow();
        assertThat(anexo.corpo()).contains("src=\"cid:" + MarcaEmail.CID_LOGO + "\"").doesNotContain(url);
        assertThat(anexo.png()).containsExactly(1, 2, 3);

        // sem logotipo no HTML: nada a anexar
        assertThat(marca.paraAnexo("<p>sem logo</p>")).isEmpty();
    }
}
