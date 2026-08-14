import {
    initializeApp
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";

import {
    getAuth,
    setPersistence,
    browserLocalPersistence,
    browserSessionPersistence,
    signInWithEmailAndPassword,
    onAuthStateChanged,
    signOut
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js";

import {
    getFirestore,
    collection,
    doc,
    getDoc,
    getDocs,
    addDoc,
    setDoc,
    updateDoc,
    deleteDoc,
    query,
    where,
    orderBy,
    limit,
    serverTimestamp
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js";

import {
    getStorage,
    ref,
    uploadBytes,
    getDownloadURL,
    deleteObject
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-storage.js";

import {
    getMessaging,
    getToken,
    onMessage
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-messaging.js";


/* =========================================================
   Firebase Configuration
   ========================================================= */

const firebaseConfig = {
    apiKey: "AIzaSyBVc76ogxOgOOAvQtTK6K7eSUCOlroaiqQ",
    authDomain: "app-system-35210.firebaseapp.com",
    projectId: "app-system-35210",
    storageBucket: "app-system-35210.firebasestorage.app",
    messagingSenderId: "363009494893",
    appId: "1:363009494893:web:a11dd634918adc0206d464"
};


/* =========================================================
   Initialize Firebase
   ========================================================= */

const app = initializeApp(firebaseConfig);

const auth = getAuth(app);

const db = getFirestore(app);

const storage = getStorage(app);


/*
 * Messaging قد لا يعمل في كل بيئات المتصفح.
 * لذلك نجهزه بحذر.
 */

let messaging = null;

try {
    messaging = getMessaging(app);
} catch (error) {
    console.warn(
        "Firebase Messaging is unavailable:",
        error
    );
}


/* =========================================================
   Authentication
   ========================================================= */

async function setAdminPersistence(rememberMe = true) {

    await setPersistence(
        auth,
        rememberMe
            ? browserLocalPersistence
            : browserSessionPersistence
    );

}


/**
 * تسجيل دخول الأدمن.
 *
 * ملاحظة:
 * Firebase Authentication يستخدم
 * Email + Password وليس Username.
 */

async function adminLogin(
    email,
    password,
    rememberMe = true
) {

    if (!email || !password) {
        throw new Error(
            "البريد الإلكتروني وكلمة المرور مطلوبان."
        );
    }

    await setAdminPersistence(
        rememberMe
    );

    const credential =
        await signInWithEmailAndPassword(
            auth,
            email.trim(),
            password
        );

    return credential.user;
}


/**
 * تسجيل خروج الأدمن.
 */

async function adminLogout() {

    await signOut(auth);

}


/**
 * مراقبة حالة تسجيل الدخول.
 */

function watchAdminAuth(callback) {

    return onAuthStateChanged(
        auth,
        callback
    );

}


/* =========================================================
   Admin Authorization
   ========================================================= */

/*
 * مهم جدًا:
 * تسجيل الدخول وحده لا يعني امتلاك صلاحيات الأدمن.
 *
 * هنا نتحقق من وجود وثيقة الأدمن في:
 *
 * admins/{uid}
 *
 * ولا نعتمد على JavaScript وحده للحماية.
 * الحماية الحقيقية ستكون في Firestore Security Rules.
 */

async function isAdminUser(user) {

    if (!user) {
        return false;
    }

    const adminRef =
        doc(
            db,
            "admins",
            user.uid
        );

    const snapshot =
        await getDoc(adminRef);

    if (!snapshot.exists()) {
        return false;
    }

    const data =
        snapshot.data();

    return data.isActive === true;
}


async function getAdminProfile(user) {

    if (!user) {
        return null;
    }

    const adminRef =
        doc(
            db,
            "admins",
            user.uid
        );

    const snapshot =
        await getDoc(adminRef);

    if (!snapshot.exists()) {
        return null;
    }

    return {
        id: snapshot.id,
        ...snapshot.data()
    };
}


/* =========================================================
   Generic Firestore Helpers
   ========================================================= */

async function getCollectionData(
    collectionName,
    options = {}
) {

    let collectionRef =
        collection(
            db,
            collectionName
        );

    let q = collectionRef;


    if (
        options.whereField &&
        options.whereOperator &&
        options.whereValue !== undefined
    ) {

        q = query(
            collectionRef,
            where(
                options.whereField,
                options.whereOperator,
                options.whereValue
            )
        );

    }


    if (options.orderField) {

        q = query(
            q,
            orderBy(
                options.orderField,
                options.orderDirection || "desc"
            )
        );

    }


    if (options.limitCount) {

        q = query(
            q,
            limit(
                options.limitCount
            )
        );

    }


    const snapshot =
        await getDocs(q);


    return snapshot.docs.map(
        item => ({
            id: item.id,
            ...item.data()
        })
    );

}


/* =========================================================
   Products
   ========================================================= */

async function getProducts() {

    return getCollectionData(
        "products",
        {
            orderField: "createdAt",
            orderDirection: "desc"
        }
    );

}


async function getProduct(
    productId
) {

    const productRef =
        doc(
            db,
            "products",
            productId
        );

    const snapshot =
        await getDoc(productRef);

    if (!snapshot.exists()) {
        return null;
    }

    return {
        id: snapshot.id,
        ...snapshot.data()
    };

}


async function addProduct(
    productData
) {

    if (
        !productData ||
        !productData.name
    ) {
        throw new Error(
            "اسم المنتج مطلوب."
        );
    }


    return addDoc(
        collection(
            db,
            "products"
        ),
        {
            ...productData,

            isAvailable:
                productData.isAvailable !== false,

            isNew:
                productData.isNew === true,

            isFeatured:
                productData.isFeatured === true,

            views:
                Number(
                    productData.views || 0
                ),

            createdAt:
                serverTimestamp(),

            updatedAt:
                serverTimestamp()
        }
    );

}


async function updateProduct(
    productId,
    productData
) {

    const productRef =
        doc(
            db,
            "products",
            productId
        );

    await updateDoc(
        productRef,
        {
            ...productData,
            updatedAt:
                serverTimestamp()
        }
    );

}


async function deleteProduct(
    productId
) {

    const productRef =
        doc(
            db,
            "products",
            productId
        );

    await deleteDoc(
        productRef
    );

}


/* =========================================================
   Categories
   ========================================================= */

async function getCategories() {

    return getCollectionData(
        "categories",
        {
            orderField: "sortOrder",
            orderDirection: "asc"
        }
    );

}


async function addCategory(
    categoryData
) {

    return addDoc(
        collection(
            db,
            "categories"
        ),
        {
            ...categoryData,

            isActive:
                categoryData.isActive !== false,

            sortOrder:
                Number(
                    categoryData.sortOrder || 0
                ),

            createdAt:
                serverTimestamp(),

            updatedAt:
                serverTimestamp()
        }
    );

}


async function updateCategory(
    categoryId,
    categoryData
) {

    await updateDoc(
        doc(
            db,
            "categories",
            categoryId
        ),
        {
            ...categoryData,
            updatedAt:
                serverTimestamp()
        }
    );

}


async function deleteCategory(
    categoryId
) {

    await deleteDoc(
        doc(
            db,
            "categories",
            categoryId
        )
    );

}


/* =========================================================
   Store Information
   ========================================================= */

async function getStoreInfo() {

    const storeRef =
        doc(
            db,
            "store_info",
            "main"
        );

    const snapshot =
        await getDoc(storeRef);

    if (!snapshot.exists()) {
        return {};
    }

    return snapshot.data();

}


async function saveStoreInfo(
    storeData
) {

    await setDoc(
        doc(
            db,
            "store_info",
            "main"
        ),
        {
            ...storeData,
            updatedAt:
                serverTimestamp()
        },
        {
            merge: true
        }
    );

}


/* =========================================================
   Branches
   ========================================================= */

async function getBranches() {

    return getCollectionData(
        "branches",
        {
            orderField: "name",
            orderDirection: "asc"
        }
    );

}


async function addBranch(
    branchData
) {

    return addDoc(
        collection(
            db,
            "branches"
        ),
        {
            ...branchData,

            isActive:
                branchData.isActive !== false,

            createdAt:
                serverTimestamp(),

            updatedAt:
                serverTimestamp()
        }
    );

}


async function updateBranch(
    branchId,
    branchData
) {

    await updateDoc(
        doc(
            db,
            "branches",
            branchId
        ),
        {
            ...branchData,
            updatedAt:
                serverTimestamp()
        }
    );

}


async function deleteBranch(
    branchId
) {

    await deleteDoc(
        doc(
            db,
            "branches",
            branchId
        )
    );

}


/* =========================================================
   Offers
   ========================================================= */

async function getOffers() {

    return getCollectionData(
        "offers",
        {
            orderField: "startDate",
            orderDirection: "desc"
        }
    );

}


async function addOffer(
    offerData
) {

    return addDoc(
        collection(
            db,
            "offers"
        ),
        {
            ...offerData,

            isActive:
                offerData.isActive !== false,

            createdAt:
                serverTimestamp(),

            updatedAt:
                serverTimestamp()
        }
    );

}


async function updateOffer(
    offerId,
    offerData
) {

    await updateDoc(
        doc(
            db,
            "offers",
            offerId
        ),
        {
            ...offerData,
            updatedAt:
                serverTimestamp()
        }
    );

}


async function deleteOffer(
    offerId
) {

    await deleteDoc(
        doc(
            db,
            "offers",
            offerId
        )
    );

}


/* =========================================================
   Comments
   ========================================================= */

async function getComments() {

    return getCollectionData(
        "comments",
        {
            orderField: "createdAt",
            orderDirection: "desc"
        }
    );

}


async function updateCommentVisibility(
    commentId,
    isVisible
) {

    await updateDoc(
        doc(
            db,
            "comments",
            commentId
        ),
        {
            isVisible:
                Boolean(isVisible),

            updatedAt:
                serverTimestamp()
        }
    );

}


async function deleteComment(
    commentId
) {

    await deleteDoc(
        doc(
            db,
            "comments",
            commentId
        )
    );

}


/* =========================================================
   Notifications
   ========================================================= */

async function saveNotification(
    notificationData
) {

    return addDoc(
        collection(
            db,
            "notifications"
        ),
        {
            ...notificationData,

            isActive: true,

            createdAt:
                serverTimestamp()
        }
    );

}


/* =========================================================
   Invoices
   ========================================================= */

async function getInvoices() {

    return getCollectionData(
        "invoices",
        {
            orderField: "createdAt",
            orderDirection: "desc"
        }
    );

}


async function createInvoice(
    invoiceData
) {

    return addDoc(
        collection(
            db,
            "invoices"
        ),
        {
            ...invoiceData,

            createdAt:
                serverTimestamp(),

            updatedAt:
                serverTimestamp()
        }
    );

}


/* =========================================================
   Settings
   ========================================================= */

async function getAppSettings() {

    const settingsRef =
        doc(
            db,
            "settings",
            "app"
        );

    const snapshot =
        await getDoc(
            settingsRef
        );

    if (!snapshot.exists()) {
        return {};
    }

    return snapshot.data();

}


async function saveAppSettings(
    settings
) {

    await setDoc(
        doc(
            db,
            "settings",
            "app"
        ),
        {
            ...settings,
            updatedAt:
                serverTimestamp()
        },
        {
            merge: true
        }
    );

}


/* =========================================================
   Storage
   ========================================================= */

/**
 * رفع صورة إلى Firebase Storage.
 *
 * folder:
 * products
 * categories
 * branches
 * offers
 * store
 */

async function uploadImage(
    file,
    folder
) {

    if (!file) {
        throw new Error(
            "لم يتم اختيار صورة."
        );
    }


    const safeName =
        String(file.name)
            .replace(
                /[^a-zA-Z0-9._-]/g,
                "_"
            );


    const uniqueName =
        `${Date.now()}_${safeName}`;


    const storagePath =
        `${folder}/${uniqueName}`;


    const storageRef =
        ref(
            storage,
            storagePath
        );


    await uploadBytes(
        storageRef,
        file,
        {
            contentType:
                file.type
        }
    );


    const downloadUrl =
        await getDownloadURL(
            storageRef
        );


    return {
        url: downloadUrl,
        path: storagePath,
        name: uniqueName
    };

}


/**
 * حذف صورة من Storage.
 */

async function deleteImage(
    storagePath
) {

    if (!storagePath) {
        return;
    }


    const storageRef =
        ref(
            storage,
            storagePath
        );


    await deleteObject(
        storageRef
    );

}


/* =========================================================
   Push Notifications
   ========================================================= */

/**
 * طلب إذن الإشعارات.
 */

async function requestNotificationPermission() {

    if (!messaging) {
        return null;
    }


    if (
        !("Notification" in window)
    ) {
        return null;
    }


    const permission =
        await Notification.requestPermission();


    if (
        permission !== "granted"
    ) {

        return null;

    }


    try {

        const token =
            await getToken(
                messaging
            );

        return token || null;

    } catch (error) {

        console.warn(
            "FCM token error:",
            error
        );

        return null;

    }

}


/**
 * استقبال إشعار أثناء فتح الموقع.
 */

function listenForForegroundMessages(
    callback
) {

    if (!messaging) {
        return () => {};
    }


    return onMessage(
        messaging,
        payload => {

            if (
                typeof callback ===
                "function"
            ) {

                callback(
                    payload
                );

            }

        }
    );

}


/* =========================================================
   Export
   ========================================================= */

window.SarahStoreFirebase = {

    app,
    auth,
    db,
    storage,

    adminLogin,
    adminLogout,
    watchAdminAuth,
    isAdminUser,
    getAdminProfile,

    getCollectionData,

    getProducts,
    getProduct,
    addProduct,
    updateProduct,
    deleteProduct,

    getCategories,
    addCategory,
    updateCategory,
    deleteCategory,

    getStoreInfo,
    saveStoreInfo,

    getBranches,
    addBranch,
    updateBranch,
    deleteBranch,

    getOffers,
    addOffer,
    updateOffer,
    deleteOffer,

    getComments,
    updateCommentVisibility,
    deleteComment,

    saveNotification,

    getInvoices,
    createInvoice,

    getAppSettings,
    saveAppSettings,

    uploadImage,
    deleteImage,

    requestNotificationPermission,
    listenForForegroundMessages

};


console.log(
    "Sarah Store Firebase initialized successfully."
);