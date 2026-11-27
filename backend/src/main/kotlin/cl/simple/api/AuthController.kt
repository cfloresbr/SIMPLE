package cl.simple.api

import cl.simple.model.User
import cl.simple.repo.UserRepository
import cl.simple.security.JwtService
import cl.simple.security.Passwords
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

data class LoginReq(val email:String, val password:String)
data class RegisterReq(val name:String, val email:String, val password:String, val age:Int?=null, val disability:String?=null, val education:String?=null)
data class AuthRes(val token:String, val user:UserDto)
data class UserDto(val id:Long, val name:String, val email:String, val role:String)

@RestController
@RequestMapping("/api/auth")
class AuthController(private val users:UserRepository, private val jwt:JwtService) {
    @PostMapping("/register")
    fun register(@RequestBody r:RegisterReq):AuthRes {
        val name = r.name.trim()
        val email = r.email.trim()
        if (name.isBlank()) throw ResponseStatusException(HttpStatus.BAD_REQUEST,"Ingresa tu nombre")
        if (!emailPattern.matches(email)) throw ResponseStatusException(HttpStatus.BAD_REQUEST,"Ingresa un correo válido")
        if (r.password.length < minimumPasswordLength) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST,"La contraseña debe tener al menos 8 caracteres")
        }
        if (r.password.toByteArray(Charsets.UTF_8).size > maximumBcryptPasswordBytes) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST,"La contraseña supera el máximo permitido")
        }
        if (users.findByEmail(email) != null) throw ResponseStatusException(HttpStatus.CONFLICT,"El correo ya está registrado")
        val u = users.save(User(name=name,email=email,passwordHash=Passwords.encoder.encode(r.password),
            age=r.age,disability=r.disability,education=r.education))
        return AuthRes(jwt.token(u),UserDto(u.id,u.name,u.email,u.role.name))
    }

    @PostMapping("/login")
    fun login(@RequestBody r:LoginReq):AuthRes {
        val email = r.email.trim()
        val u = users.findByEmail(email) ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciales inválidas")
        if (!Passwords.encoder.matches(r.password,u.passwordHash))
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciales inválidas")
        return AuthRes(jwt.token(u),UserDto(u.id,u.name,u.email,u.role.name))
    }

    private companion object {
        const val minimumPasswordLength = 8
        const val maximumBcryptPasswordBytes = 72
        val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}
