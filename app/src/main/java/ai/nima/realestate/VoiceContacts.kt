package ai.nima.realestate

import android.content.Context
import android.provider.ContactsContract

data class PhoneContact(val name: String, val number: String)
data class ContactCommand(val action: Action, val name: String, val message: String = "") {
    enum class Action { FIND, CALL, TEXT }
}

object VoiceContacts {
    private fun normalize(value: String) = value.trim().lowercase()
        .replace('ي', 'ی').replace('ك', 'ک')
        .replace("\u200c", " ").replace(Regex("\\s+"), " ")

    fun parse(input: String): ContactCommand? {
        val text = normalize(input)
        val message = Regex("^(?:به )?(.+?) (?:پیام بده|پیامک بده|اس ام اس بده)(?: (?:که|بگو|متن) (.+))?$").matchEntire(text)
        if (message != null) return ContactCommand(ContactCommand.Action.TEXT, message.groupValues[1], message.groupValues[2])
        val messageFirst = Regex("^(?:پیام بده|پیامک بده|اس ام اس بده) به (.+?)(?: (?:که|بگو|متن) (.+))?$").matchEntire(text)
        if (messageFirst != null) return ContactCommand(ContactCommand.Action.TEXT, messageFirst.groupValues[1], messageFirst.groupValues[2])
        val call = Regex("^(?:به )?(.+?) (?:زنگ بزن|تماس بگیر)$").matchEntire(text)
        if (call != null) return ContactCommand(ContactCommand.Action.CALL, call.groupValues[1])
        val callFirst = Regex("^(?:زنگ بزن|تماس بگیر) (?:به |با )?(.+)$").matchEntire(text)
        if (callFirst != null) return ContactCommand(ContactCommand.Action.CALL, callFirst.groupValues[1])
        val find = Regex("^(?:مخاطب|شماره|شماره تماس) (.+?) (?:رو|را)? ?(?:بیار|پیدا کن|نشون بده)$").matchEntire(text)
        return find?.let { ContactCommand(ContactCommand.Action.FIND, it.groupValues[1]) }
    }

    fun search(context: Context, query: String): List<PhoneContact> {
        val found = mutableListOf<PhoneContact>()
        val columns = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER)
        context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            columns, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow(columns[0])
            val numberIndex = cursor.getColumnIndexOrThrow(columns[1])
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex) ?: continue
                val number = cursor.getString(numberIndex) ?: continue
                if (normalize(name).contains(normalize(query))) found.add(PhoneContact(name, number))
            }
        }
        return found.distinctBy { it.name to it.number }.sortedWith(compareBy<PhoneContact> {
            normalize(it.name) != normalize(query)
        }.thenBy { it.name }).take(20)
    }
}
