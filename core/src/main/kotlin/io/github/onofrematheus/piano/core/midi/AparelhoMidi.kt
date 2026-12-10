package io.github.onofrematheus.piano.core.midi

/**
 * Descrição simples de um aparelho MIDI, sem nada do Android (no `:app`, vem do `MidiDeviceInfo`).
 *
 * [portasDeSaida] são as portas pelas quais o aparelho **envia** dados ao app (as "output ports"
 * do Android): é por uma delas que as notas do piano chegam.
 */
data class AparelhoMidi(
    val id: Int,
    val nome: String?,
    val fabricante: String?,
    val produto: String?,
    val portasDeSaida: Int,
    val usb: Boolean,
)

/**
 * Escolhe o aparelho de onde o app vai ouvir, ou `null` se nenhum servir.
 *
 * Só servem aparelhos **USB** com porta de saída. Aparelhos virtuais (de outros apps) e Bluetooth
 * ficam de fora até existir a escolha manual, na tela Configurações: abrir um aparelho virtual
 * ligaria o serviço do outro app, e o Início mostraria "Piano conectado: <app>".
 *
 * Entre os que servem, vence o de menor [AparelhoMidi.id]: o Android dá ids crescentes, então é o
 * conectado há mais tempo. O resultado não depende da ordem da lista.
 */
fun escolherDispositivo(aparelhos: List<AparelhoMidi>): AparelhoMidi? =
    aparelhos
        .filter { it.usb && it.portasDeSaida > 0 }
        .minByOrNull { it.id }

/**
 * Nome para mostrar ao aluno: o nome do aparelho; se ele não tiver, "fabricante produto" (ou só
 * o que existir dos dois); se não houver nada, `null` (a interface mostra um texto genérico).
 */
fun AparelhoMidi.nomeExibido(): String? {
    val nomeLimpo = nome?.trim().orEmpty()
    if (nomeLimpo.isNotEmpty()) return nomeLimpo
    val partes = listOfNotNull(fabricante, produto).map { it.trim() }.filter { it.isNotEmpty() }
    return if (partes.isEmpty()) null else partes.joinToString(" ")
}
