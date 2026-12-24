import dev.death.audio.refreshEachFolder

suspend fun main(){
    val saved=mutableMapOf("offline" to listOf("saved"),"empty" to emptyList(),"deleted" to listOf("old"))
    val failures=refreshEachFolder(saved.keys.toList(),{key->
        if(key=="offline")throw java.io.IOException("offline")
        saved[key]=if(key=="empty")listOf("new") else emptyList()
    }, {it.message.orEmpty()})
    check(failures==mapOf("offline" to "offline"))
    check(saved["offline"]==listOf("saved"))
    check(saved["empty"]==listOf("new"))
    check(saved["deleted"]==emptyList<String>())
    var visits=0
    try{
        refreshEachFolder(listOf("first","second"),{visits++;throw java.util.concurrent.CancellationException()},{"failure"})
        error("Cancelled scan continued")
    }catch(_:java.util.concurrent.CancellationException){check(visits==1)}
    println("5 refresh isolation and cancellation checks passed")
}
