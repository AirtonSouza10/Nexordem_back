# Módulo de eventos

Guia para quem mantém o sistema. As rotas completas estão no Swagger (tags "Eventos: ...").

## Visão geral

1. A equipe cria o evento (rascunho), monta a programação (sessões), a equipe (organização, palestrantes,
   check-in), os ingressos (lotes) e os descontos, o formulário de inscrição, os e-mails e os certificados.
2. Ao publicar, o evento aparece na agenda pública (`/agenda`) e recebe inscrições.
3. Inscrições pagas ficam pendentes até a confirmação do pagamento (registrado pela equipe ou comprovante
   enviado pelo participante e aprovado).
4. No dia, o check-in lê o QR code da inscrição; a presença é marcada por sessão.
5. Depois do início, os certificados são emitidos para quem atingiu a frequência mínima e para a equipe.
6. O painel do evento (`/eventos/{id}/relatorios`) acompanha tudo e exporta os relatórios em .xlsx.

### Papéis no evento

| Papel | Pode |
|---|---|
| Gestão (gestor da unidade ou SUPER_ADMIN) | tudo, inclusive preço, publicação e equipe |
| Organização (integrante da equipe com função de organização) | inscrições, pagamentos, presença, e-mails, certificados, painel e relatórios |
| Check-in | só o check-in; não vê valores (na lista de eventos, `arrecadado` vem nulo) |

## Motor de descontos

O cálculo fica em `preco/CalculadoraPreco` (função pura, sem banco, com testes próprios).
`CalculadoraPrecoService` monta o contexto (lotes, regras, comissões da pessoa) e chama o motor.
O mesmo cálculo serve para a simulação no painel "Ingressos e descontos", para a simulação no formulário
público e para a inscrição.

### Valor base

- Evento gratuito: tudo zero (o cupom informado é marcado como inválido).
- Lote vigente na data: o de menor ordem entre os vigentes e com vagas. O limite do lote conta as inscrições
  que ocupam vaga (confirmadas e pendentes).
- Sem lote vigente: o valor base do evento. Sem nenhum dos dois, a inscrição é recusada ("Não há lote de
  ingresso disponível nesta data").

### Regras aplicáveis

Uma regra entra no cálculo se está ativa, vigente na data, com limite de usos disponível e se o critério casa:

| Critério | Casa quando |
|---|---|
| `CATEGORIA` | a categoria da inscrição é a da regra |
| `CUPOM` | o cupom informado é igual ao da regra (sem diferença de maiúsculas e espaços) |
| `MEMBRO_COMISSAO` | a pessoa é integrante aprovada da comissão da regra (ou de qualquer comissão da unidade, se a regra não tem comissão) |
| `LISTA_CPF` | o CPF está na lista da regra |
| `PRIMEIROS_N` | sempre; o N é o limite de usos |

Tipos: `PERCENTUAL` (sobre o valor), `VALOR_FIXO` (em reais, até o valor) e `ISENCAO` (zera).

### Escolha

1. Qualquer isenção aplicável vence tudo: valor final 0 e inscrição marcada como isenta.
2. Regras não cumulativas: vale só a de maior desconto em reais. Empate: maior prioridade, depois a mais antiga.
3. Regras cumulativas: aplicadas em sequência, da maior para a menor prioridade, cada percentual sobre o que
   restou.
4. Fica o **melhor** entre a melhor não cumulativa e o conjunto das cumulativas; elas não se somam. Empate: a
   não cumulativa.
5. Cada desconto é arredondado em 2 casas (HALF_EVEN) e o valor final nunca fica negativo.
6. Se a categoria ou alguma regra escolhida exige comprovante, a inscrição fica "aguardando comprovante".

O resultado (regras usadas e quanto cada uma descontou) fica gravado na inscrição (`regras_aplicadas`).
Mudar uma regra depois não altera inscrições já feitas. É desse retrato que sai o relatório "Descontos
concedidos".

Descontos padrão (`/api/v1/regras-desconto`) são modelos do sistema ou da unidade que podem ser importados
para um evento.

## Variáveis dos modelos

Os modelos de e-mail e de certificado usam a sintaxe Mustache: `{{participante.nome}}`. Trechos opcionais:
`{{#comissao.nome}}por meio da {{comissao.nome}}{{/comissao.nome}}` (só aparece se houver comissão).
Os valores são escapados; o HTML dos modelos é limpo (jsoup) antes de salvar.

### E-mails (automáticos e campanhas)

| Variável | Conteúdo |
|---|---|
| `participante.nome`, `participante.primeiroNome` | nome completo e primeiro nome |
| `participante.cpf` | CPF mascarado |
| `participante.oab`, `participante.email` | OAB e e-mail |
| `evento.titulo`, `evento.local`, `evento.endereco` | dados do evento |
| `evento.dataInicio`, `evento.horaInicio`, `evento.dataFim`, `evento.horaFim` | datas por extenso e horas |
| `evento.cargaHoraria` | carga horária total |
| `evento.link`, `evento.linkTransmissao` | página pública e transmissão |
| `evento.instrucoesPagamento` | instruções de pagamento |
| `inscricao.codigo`, `inscricao.situacao`, `inscricao.categoria`, `inscricao.valor`, `inscricao.motivo` | dados da inscrição |
| `inscricao.linkConsulta` | link de "Minha inscrição" |
| `inscricao.orientacao` | próximo passo conforme a situação (HTML gerado pelo sistema) |
| `inscricao.qrcode` | QR code para o check-in (HTML gerado pelo sistema) |
| `unidade.nome`, `comissao.nome` | organização |
| `certificado.codigo`, `certificado.urlValidacao` | certificado válido da pessoa, se houver |

Os e-mails automáticos (inscrição recebida, confirmação, pagamento confirmado, vaga liberada, cancelamento e
lembrete) são ligados por evento. Tudo passa por uma fila (`email_mensagem`) com limite por minuto e novas
tentativas; com `EMAIL_ENVIO_HABILITADO=false` a fila só acumula.

Campanhas (`/envios-email`) escolhem destinatários por grupo (confirmados, pendentes, lista de espera,
presentes, ausentes, elegíveis ao certificado, com certificado, equipe, palestrantes), por categoria ou à mão,
podem anexar o certificado de cada pessoa e arquivos extras, e podem ser agendadas. Cada e-mail de campanha
leva um link de descadastro assinado (HMAC com `JWT_SECRET`); quem se descadastra não recebe mais campanhas
(e-mails de inscrição continuam).

### Certificados

| Variável | Conteúdo |
|---|---|
| `participante.nome`, `participante.cpf`, `participante.cpfMascarado`, `participante.oab` | participante |
| `evento.titulo`, `evento.tipo`, `evento.local`, `evento.cargaHoraria` | evento |
| `evento.dataInicio`, `evento.dataFim`, `evento.periodo` | datas por extenso ("de 7 a 9 de dezembro de 2026") |
| `certificado.tipo`, `certificado.funcao`, `certificado.atividade` | para quem é e em que atuou |
| `certificado.cargaHoraria` | carga horária certificada |
| `certificado.codigo`, `certificado.urlValidacao`, `certificado.qrcode` | validação |
| `certificado.dataEmissao` | data de emissão por extenso |
| `certificado.texto` | texto configurado no evento (também aceita variáveis) |
| `unidade.nome`, `unidade.descricao`, `unidade.cidade`, `comissao.nome` | organização |
| `assinaturas` | bloco com as assinaturas configuradas no evento |
| `evento.programacao` | tabela da programação (para o verso) |

Há dois tipos de modelo: **HTML** (layout livre) e **visual** (imagem de fundo com campos posicionados no
editor de arrastar e soltar; posições em percentual da página).

## Fluxo dos certificados

1. **Configuração do evento**: modelo por tipo (participante, palestrante, organização), texto de cada tipo,
   assinaturas (imagem, nome e cargo), verso com a programação, carga horária da equipe (`SESSAO_OU_EVENTO`
   ou `EVENTO`) e a opção "emitir ao finalizar".
2. **Elegibilidade**: participantes com inscrição confirmada e frequência maior ou igual à mínima do evento
   (percentual de presença nas sessões). Equipe (menos check-in) é sempre elegível.
3. **Emissão**: só depois do início do evento e com o evento publicado. Pode ser em lote (em segundo plano,
   com acompanhamento) ou de uma pessoa. Cada certificado recebe um código de validação, o PDF é gerado e
   guardado com o hash SHA-256, e ninguém recebe dois certificados válidos do mesmo tipo.
4. **Emitir ao finalizar**: se ligado, ao finalizar o evento o lote dos elegíveis sem certificado começa
   sozinho e os certificados vão por e-mail.
5. **Envio por e-mail**: todos os não enviados ou os escolhidos, pela fila de e-mails, com o PDF anexo.
6. **Reemissão**: gera um certificado novo (novo código) e marca o anterior como substituído.
7. **Revogação**: exige motivo; a validação pública passa a mostrar "revogado" com o motivo e a data.
8. **Validação pública**: `/validar/{codigo}` (QR code do certificado) mostra nome, evento, carga horária,
   situação e o hash do arquivo. O participante baixa os seus em "Minha inscrição" (código + CPF).

Tudo isso fica na auditoria: configuração, emissão, reemissão, revogação e envio por e-mail.

## Painel e relatórios

`GET /api/v1/eventos/{id}/relatorios` (organização do evento) devolve:

- indicadores: inscritos (ocupando vaga), confirmados, pendentes de pagamento e de comprovante, lista de
  espera, cancelados, vagas restantes, presentes, elegíveis ao certificado, certificados válidos e revogados,
  e-mails enviados e com falha;
- arrecadação: prevista (soma do valor final das inscrições que ocupam vaga), confirmada (pagamentos
  confirmados), a receber, descontos concedidos e isentos;
- inscrições por situação, por categoria e por dia; descontos por regra; presença por sessão; certificados
  por tipo.

`GET /api/v1/eventos/{id}/relatorios/exportar` gera a planilha com as abas Resumo, Por categoria, Descontos,
Presença por sessão, Certificados, Certificados emitidos e Inscrições por dia. A exportação fica na auditoria.
A listagem de eventos traz, para cada evento, as vagas ocupadas (`ocupadas`) e o valor confirmado
(`arrecadado`).

## Auditoria

| Ação | Entidade | Registro |
|---|---|---|
| Criar, alterar ou excluir lote | `LoteIngresso` | antes e depois |
| Criar, alterar, importar ou excluir regra de desconto | `RegraDesconto` | antes e depois |
| Registrar, confirmar, recusar ou estornar pagamento | `Pagamento` | antes e depois |
| Configurar, emitir, reemitir ou revogar certificado | `ConfiguracaoCertificadoEvento`, `Certificado` | antes e depois |
| Enviar certificados por e-mail | `EnvioCertificado` | quantos foram para a fila e quais |
| Criar, cancelar ou reenviar falhas de campanha | `EnvioEmail` | resumo da campanha |
| Reenviar e-mail do evento | `EmailMensagem` | destinatário ou quantidade |
| Exportar relatórios ou inscrições | `Exportacao` | filtros usados |
