package org.yearup.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.yearup.models.User;
import org.yearup.repository.UserRepository;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService
{
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository)
    {
        this.userRepository = userRepository;
    }

    public List<User> getAll()
    {
        return userRepository.findAll();
    }

    public User getUserById(int userId)
    {
        return userRepository.findById(userId).orElse(null);
    }

    public User getByUserName(String username)
    {
        return userRepository.findByUsername(username);
    }

    public int getIdByUsername(String username)
    {
        User user = userRepository.findByUsername(username);
        return user != null ? user.getId() : -1;
    }
    /**
     * Locks the customer's row until the caller's transaction ends. Every cart
     * change and every checkout takes this lock first, so two requests of the same
     * customer run one after the other.
     *
     * @param userId the customer to lock
     * @throws ResponseStatusException 404 if the user does not exist
     * @throws org.springframework.transaction.IllegalTransactionStateException
     *         if the caller has no transaction
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUserForCartUpdate(int userId)
    {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));
    }

    public boolean exists(String username)
    {
        return userRepository.existsByUsername(username);
    }

    /**
     * Saves a user. The plain password is replaced by its BCrypt hash first.
     *
     * @param user the user with a plain password
     * @return the saved user
     */
    public User create(User user)
    {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

}
